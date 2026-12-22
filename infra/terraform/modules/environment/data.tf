# Environment module, data tier (FTW-48 / ADR-004): everything that holds the
# state of one environment, so the EC2 replicas stay stateless and the ALB can
# send any request to any of them.
#
#   PostgreSQL 16 (RDS, pgvector) - business data, Keycloak and n8n databases
#   Redis 7 (ElastiCache)         - live map state and gateway rate limits
#   SQS + DLQ                     - asynchronous vector indexing
#   DynamoDB                      - command audit (ADR-012 / ADR-025)
#   MongoDB                       - Atlas M0, outside AWS (URI in SSM, see ssm.tf)

# -----------------------------------------------------------------------------
# Security groups: sg-ec2-<env> (HTTP from the ALB only, GPS from the internet)
# and sg-data-<env> (from sg-ec2-<env> only). QA replicas can never reach PROD
# data and vice versa.
# -----------------------------------------------------------------------------

resource "aws_security_group" "ec2" {
  name_prefix = "${local.name}-ec2-"
  description = "FleetPulse ${var.env} replicas: HTTP from the ALB only"
  vpc_id      = var.vpc_id

  tags = { Name = "${local.name}-ec2" }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "ec2_http_from_alb" {
  security_group_id            = aws_security_group.ec2.id
  description                  = "Caddy on port 80, from the ALB"
  referenced_security_group_id = var.alb_security_group_id
  from_port                    = 80
  to_port                      = 80
  ip_protocol                  = "tcp"
}

# The trackers use mobile networks without a fixed range. gps-gateway closes an unknown IMEI.
resource "aws_vpc_security_group_ingress_rule" "ec2_gps" {
  security_group_id = aws_security_group.ec2.id
  description       = "GS10G trackers (GT06 over TCP)"
  cidr_ipv4         = "0.0.0.0/0"
  from_port         = 5023
  to_port           = 5023
  ip_protocol       = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "ec2_all" {
  security_group_id = aws_security_group.ec2.id
  description       = "Egress: Docker Hub, GitHub, Atlas, AWS APIs, data tier"
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_security_group" "data" {
  name_prefix = "${local.name}-data-"
  description = "FleetPulse ${var.env} data tier: 5432 and 6379 from the ${var.env} replicas only"
  vpc_id      = var.vpc_id

  tags = { Name = "${local.name}-data" }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "data" {
  for_each = { postgres = 5432, redis = 6379 }

  security_group_id            = aws_security_group.data.id
  description                  = "${each.key} from the ${var.env} replicas"
  referenced_security_group_id = aws_security_group.ec2.id
  from_port                    = each.value
  to_port                      = each.value
  ip_protocol                  = "tcp"
}

# -----------------------------------------------------------------------------
# PostgreSQL 16 on RDS. pgvector ships with RDS PostgreSQL 16; the extension
# and the `keycloak` database are created by the replicas at boot
# (user_data.sh.tftpl), because the RDS API only creates one database.
# -----------------------------------------------------------------------------

resource "random_password" "postgres" {
  length  = 32
  special = false
}

resource "aws_db_subnet_group" "this" {
  name       = "${local.name}-pg"
  subnet_ids = var.data_subnet_ids

  tags = { Name = "${local.name}-pg" }
}

resource "aws_db_instance" "postgres" {
  identifier     = "${local.name}-pg"
  engine         = "postgres"
  engine_version = var.db_engine_version
  instance_class = var.db_instance_class

  allocated_storage = var.db_allocated_storage
  storage_type      = "gp3"
  storage_encrypted = true

  db_name  = "fleetpulse"
  username = "fleetpulse"
  password = random_password.postgres.result

  multi_az               = var.db_multi_az
  db_subnet_group_name   = aws_db_subnet_group.this.name
  vpc_security_group_ids = [aws_security_group.data.id]
  publicly_accessible    = false

  backup_retention_period    = var.db_backup_retention_days
  auto_minor_version_upgrade = true
  apply_immediately          = true

  # The Learner Lab account is temporary: no final snapshot, so `destroy`
  # works the first time. Flip both for a real production account.
  deletion_protection = var.deletion_protection
  skip_final_snapshot = !var.deletion_protection

  final_snapshot_identifier = var.deletion_protection ? "${local.name}-pg-final" : null

  tags = { Name = "${local.name}-pg" }
}

# -----------------------------------------------------------------------------
# Redis 7 on ElastiCache, TLS in transit + AUTH token (REDIS_PASSWORD).
# One node in QA; PROD can add replicas for Multi-AZ automatic failover.
# -----------------------------------------------------------------------------

resource "random_password" "redis" {
  length  = 32
  special = false
}

resource "aws_elasticache_subnet_group" "this" {
  name       = "${local.name}-redis"
  subnet_ids = var.data_subnet_ids
}

resource "aws_elasticache_replication_group" "redis" {
  replication_group_id = "${local.name}-redis"
  description          = "FleetPulse ${var.env} Redis (live state and rate limits)"

  engine         = "redis"
  engine_version = "7.1"
  node_type      = var.redis_node_type
  port           = 6379

  num_cache_clusters         = var.redis_replicas + 1
  automatic_failover_enabled = var.redis_replicas > 0
  multi_az_enabled           = var.redis_replicas > 0

  subnet_group_name  = aws_elasticache_subnet_group.this.name
  security_group_ids = [aws_security_group.data.id]

  at_rest_encryption_enabled = true
  transit_encryption_enabled = true
  auth_token                 = random_password.redis.result

  apply_immediately = true

  tags = { Name = "${local.name}-redis" }
}

# -----------------------------------------------------------------------------
# SQS: vector-sync queue with its dead-letter queue (3 receives, then DLQ).
# -----------------------------------------------------------------------------

resource "aws_sqs_queue" "vector_sync_dlq" {
  name                      = "${local.name}-vector-sync-dlq"
  message_retention_seconds = 1209600 # 14 days, the maximum
  sqs_managed_sse_enabled   = true
}

resource "aws_sqs_queue" "vector_sync" {
  name                       = "${local.name}-vector-sync"
  visibility_timeout_seconds = 60
  sqs_managed_sse_enabled    = true

  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.vector_sync_dlq.arn
    maxReceiveCount     = 3
  })
}

# -----------------------------------------------------------------------------
# DynamoDB command audit. Schema is a copy of
# infra/db/dynamodb/command-audit-table.json: PK/SK + GSI1, PAY_PER_REQUEST.
# -----------------------------------------------------------------------------

resource "aws_dynamodb_table" "command_audit" {
  name         = "${local.name}-command-audit"
  billing_mode = "PAY_PER_REQUEST"

  # Table-level keys still use hash_key/range_key in provider 6.75 (key_schema
  # is only accepted inside the GSI); the deprecation warning is expected.
  hash_key  = "PK"
  range_key = "SK"

  attribute {
    name = "PK"
    type = "S"
  }

  attribute {
    name = "SK"
    type = "S"
  }

  attribute {
    name = "GSI1PK"
    type = "S"
  }

  attribute {
    name = "GSI1SK"
    type = "S"
  }

  global_secondary_index {
    name = "GSI1"

    key_schema {
      attribute_name = "GSI1PK"
      key_type       = "HASH"
    }

    key_schema {
      attribute_name = "GSI1SK"
      key_type       = "RANGE"
    }

    projection_type = "ALL"
  }

  point_in_time_recovery {
    enabled = var.dynamodb_pitr
  }
}

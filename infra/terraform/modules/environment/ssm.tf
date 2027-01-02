# SSM Parameter Store (FTW-48): the runtime configuration of one environment,
# isolated under /fleetpulse/<env>/. Every parameter under
# /fleetpulse/<env>/env/ becomes one KEY=value line of the .env file that the
# replicas pass to `docker compose` (see user_data.sh.tftpl), so the parameter
# name is exactly the variable name compose expects.
#
# Generated secrets live in the Terraform state, which sits in a private,
# KMS-encrypted, versioned S3 bucket (bootstrap/). Values that come from
# outside AWS (MongoDB Atlas URI, Docker Hub token) are created with a
# placeholder and filled by hand once; Terraform ignores later changes to them.

resource "random_password" "keycloak_admin" {
  length  = 24
  special = false
}

resource "random_password" "keycloak_backend" {
  length  = 40
  special = false
}

# Service account that starts the internal jobs (FTW-215).
resource "random_password" "keycloak_scheduler" {
  length  = 40
  special = false
}

resource "random_password" "n8n" {
  length  = 40
  special = false
}

resource "random_password" "n8n_webhook" {
  length  = 40
  special = false
}

# Strapi (FTW-58 / FTW-126): different secrets in each environment, kept in the encrypted state.
resource "random_password" "cms_app_key" {
  count   = 4
  length  = 32
  special = false
}

resource "random_password" "cms" {
  for_each = toset(["API_TOKEN_SALT", "ADMIN_JWT_SECRET", "TRANSFER_TOKEN_SALT", "JWT_SECRET", "ENCRYPTION_KEY"])
  length   = 40
  special  = false
}

locals {
  env_path = "/fleetpulse/${var.env}/env"

  plain_env = merge(
    {
      APP_ENV         = var.env
      AWS_REGION      = var.region
      PUBLIC_HOSTNAME = var.hostnames[0]
      # Caddy listens on plain HTTP behind the ALB, which ends TLS.
      SITE_ADDRESS = ":80"
      # Required by compose interpolation; unused because the ALB holds the certificate.
      ACME_EMAIL = "ops@${var.hostnames[0]}"

      POSTGRES_DB   = aws_db_instance.postgres.db_name
      POSTGRES_USER = aws_db_instance.postgres.username
      DB_HOST       = aws_db_instance.postgres.address
      REDIS_HOST    = aws_elasticache_replication_group.redis.primary_endpoint_address

      KEYCLOAK_ADMIN = "admin"

      DYNAMODB_AUDIT_TABLE = aws_dynamodb_table.command_audit.name
      SQS_VECTOR_SYNC_URL  = aws_sqs_queue.vector_sync.url

      FRONTEND_BUCKET = terraform_data.frontend_bucket.output

      # compose.<env>.yaml interpolates these for the local postgres/mongodb
      # services even when compose.aws.yaml disables them, so they must exist.
      MONGO_INITDB_ROOT_USERNAME = "unused"
      MONGO_INITDB_ROOT_PASSWORD = "unused"
      MONGO_APP_PASSWORD         = "unused"
    },
    var.images,
    var.extra_env,
  )

  secret_env = {
    POSTGRES_PASSWORD         = random_password.postgres.result
    REDIS_PASSWORD            = random_password.redis.result
    KEYCLOAK_ADMIN_PASSWORD   = random_password.keycloak_admin.result
    KEYCLOAK_BACKEND_SECRET   = random_password.keycloak_backend.result
    KEYCLOAK_SCHEDULER_SECRET = random_password.keycloak_scheduler.result
    N8N_ENCRYPTION_KEY        = random_password.n8n.result
    N8N_WEBHOOK_SECRET        = random_password.n8n_webhook.result
    CMS_APP_KEYS              = join(",", random_password.cms_app_key[*].result)
    CMS_API_TOKEN_SALT        = random_password.cms["API_TOKEN_SALT"].result
    CMS_ADMIN_JWT_SECRET      = random_password.cms["ADMIN_JWT_SECRET"].result
    CMS_TRANSFER_TOKEN_SALT   = random_password.cms["TRANSFER_TOKEN_SALT"].result
    CMS_JWT_SECRET            = random_password.cms["JWT_SECRET"].result
    CMS_ENCRYPTION_KEY        = random_password.cms["ENCRYPTION_KEY"].result
  }

  placeholder = "REPLACE_ME"
}

# Set the project DSN in Parameter Store after apply.
resource "aws_ssm_parameter" "sentry_dsn" {
  name  = "${local.env_path}/SENTRY_DSN"
  type  = "SecureString"
  value = local.placeholder

  lifecycle {
    ignore_changes = [value]
  }
}

resource "aws_ssm_parameter" "plain" {
  for_each = local.plain_env

  name  = "${local.env_path}/${each.key}"
  type  = "String"
  value = each.value
}

resource "aws_ssm_parameter" "secret" {
  for_each = toset(keys(local.secret_env))

  name  = "${local.env_path}/${each.key}"
  type  = "SecureString"
  value = local.secret_env[each.key]
}

# MongoDB connection string used by core-api and gps-gateway.
#   mongo_mode = "ec2"   -> the environment's own MongoDB instance (mongo.tf),
#                           application user, fixed private IP.
#   mongo_mode = "atlas" -> var.atlas_mongodb_uri, e.g.
#     mongodb+srv://<user>:<password>@<cluster>.mongodb.net/fleetpulse?retryWrites=true&w=majority
#     (REPLACE_ME while empty: the replicas wait for it).
resource "aws_ssm_parameter" "mongodb_uri" {
  name = "${local.env_path}/MONGODB_URI"
  type = "SecureString"
  value = (
    local.mongo_ec2
    ? "mongodb://fleetpulse:${random_password.mongo_app[0].result}@${local.mongo_private_ip}:27017/fleetpulse?authSource=fleetpulse"
    : (var.atlas_mongodb_uri != "" ? var.atlas_mongodb_uri : local.placeholder)
  )
}

# Optional Docker Hub login. bnsampedro/fleetpulsebackend and
# bnsampedro/fleetpulsefrontend are public, so the replicas pull anonymously
# while the token is REPLACE_ME; set a read-only access token if the
# repositories become private or hit the anonymous pull rate limit.
resource "aws_ssm_parameter" "dockerhub_username" {
  name  = "/fleetpulse/${var.env}/dockerhub/USERNAME"
  type  = "String"
  value = var.dockerhub_username
}

resource "aws_ssm_parameter" "dockerhub_token" {
  name  = "/fleetpulse/${var.env}/dockerhub/TOKEN"
  type  = "SecureString"
  value = local.placeholder

  lifecycle {
    ignore_changes = [value]
  }
}

# SMTP settings are filled by hand after the environment is provisioned.
resource "aws_ssm_parameter" "automation" {
  for_each = toset([
    "SMTP_HOST",
    "SMTP_PORT",
    "SMTP_USER",
    "SMTP_PASSWORD",
    "ALERT_EMAIL_FROM",
    "ALERT_EMAIL_TO",
  ])

  name  = "${local.env_path}/${each.key}"
  type  = each.key == "SMTP_PASSWORD" ? "SecureString" : "String"
  value = local.placeholder

  lifecycle {
    ignore_changes = [value]
  }
}

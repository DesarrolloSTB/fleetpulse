# MongoDB for one environment (FTW-48), used when mongo_mode = "ec2" (the
# default). The replicas are stateless and the ALB spreads requests across
# them, so MongoDB cannot run inside each replica: every replica of the
# environment shares this single instance instead.
#
#   - one EC2 (Amazon Linux 2023) running mongo:8.0.38, the same image as the
#     local compose, initialised with infra/db/mongo/10-init-mongo.js (collections,
#     indexes, TTL) and 20-init-users.js (application user with readWrite);
#   - data on a separate encrypted EBS volume, so the instance can be replaced
#     without losing the GPS history;
#   - a fixed private IP, so MONGODB_URI never changes;
#   - port 27017 reachable only from this environment's replicas (sg-mongo).
#
# It sits in a public subnet only to pull the image (there is no NAT); its
# security group accepts nothing from the internet. It is a single instance:
# good enough for QA and the course demo, not a replica set.
#
# mongo_mode = "atlas" skips all of this and uses var.atlas_mongodb_uri.

locals {
  mongo_ec2 = var.mongo_mode == "ec2"
  # Fixed host inside the first public subnet: .10 for QA, .11 for PROD.
  mongo_private_ip = cidrhost(data.aws_subnet.mongo.cidr_block, var.env == "qa" ? 10 : 11)
}

data "aws_subnet" "mongo" {
  id = var.public_subnet_ids[0]
}

resource "random_password" "mongo_root" {
  count = local.mongo_ec2 ? 1 : 0

  length  = 32
  special = false
}

resource "random_password" "mongo_app" {
  count = local.mongo_ec2 ? 1 : 0

  length  = 32
  special = false
}

# Read by the MongoDB instance at first boot; never written to the .env.
resource "aws_ssm_parameter" "mongo_root_password" {
  count = local.mongo_ec2 ? 1 : 0

  name  = "/fleetpulse/${var.env}/mongo/ROOT_PASSWORD"
  type  = "SecureString"
  value = random_password.mongo_root[0].result
}

resource "aws_ssm_parameter" "mongo_app_password" {
  count = local.mongo_ec2 ? 1 : 0

  name  = "/fleetpulse/${var.env}/mongo/APP_PASSWORD"
  type  = "SecureString"
  value = random_password.mongo_app[0].result
}

resource "aws_security_group" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  name_prefix = "${local.name}-mongo-"
  description = "FleetPulse ${var.env} MongoDB: 27017 from the ${var.env} replicas only"
  vpc_id      = var.vpc_id

  tags = { Name = "${local.name}-mongo" }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_ingress_rule" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  security_group_id            = aws_security_group.mongo[0].id
  description                  = "MongoDB from the ${var.env} replicas"
  referenced_security_group_id = aws_security_group.ec2.id
  from_port                    = 27017
  to_port                      = 27017
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_egress_rule" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  security_group_id = aws_security_group.mongo[0].id
  description       = "Egress: Docker Hub, GitHub, AWS APIs"
  cidr_ipv4         = "0.0.0.0/0"
  ip_protocol       = "-1"
}

resource "aws_ebs_volume" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  availability_zone = data.aws_subnet.mongo.availability_zone
  size              = var.mongo_volume_size
  type              = "gp3"
  # Learner Lab's voclabs role cannot use the aws/ebs KMS key; encrypted EBS launches fail with Client.InternalError.
  encrypted = false

  tags = { Name = "${local.name}-mongo-data" }
}

resource "aws_instance" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  ami                    = data.aws_ami.al2023.id
  instance_type          = var.mongo_instance_type
  subnet_id              = data.aws_subnet.mongo.id
  private_ip             = local.mongo_private_ip
  vpc_security_group_ids = [aws_security_group.mongo[0].id]
  iam_instance_profile   = data.aws_iam_instance_profile.replica.name

  user_data = templatefile("${path.module}/mongo_user_data.sh.tftpl", {
    env        = var.env
    region     = var.region
    repo_raw   = replace(trimsuffix(var.repo_url, ".git"), "https://github.com/", "https://raw.githubusercontent.com/")
    git_branch = var.git_branch
    volume_id  = replace(aws_ebs_volume.mongo[0].id, "-", "")
  })

  metadata_options {
    http_endpoint = "enabled"
    http_tokens   = "required"
  }

  root_block_device {
    volume_size = 30
    volume_type = "gp3"
    # Learner Lab's voclabs role cannot use the aws/ebs KMS key; encrypted EBS launches fail with Client.InternalError.
    encrypted = false
  }

  tags = { Name = "${local.name}-mongo", Environment = var.env, Role = "mongodb" }

  # A newer AMI or edited user data must not replace the instance by itself:
  # the data volume survives a replacement, but it should be a decision.
  lifecycle {
    ignore_changes = [ami, user_data]
  }

  depends_on = [aws_ssm_parameter.mongo_root_password, aws_ssm_parameter.mongo_app_password]
}

resource "aws_volume_attachment" "mongo" {
  count = local.mongo_ec2 ? 1 : 0

  device_name = "/dev/sdf"
  volume_id   = aws_ebs_volume.mongo[0].id
  instance_id = aws_instance.mongo[0].id
}

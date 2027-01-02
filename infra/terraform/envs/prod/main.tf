# PROD environment (FTW-48), branch `main`. Reads the VPC, subnets and ALB
# listener from envs/shared and adds this environment's data tier, SSM
# configuration, replicas and host rule (modules/environment).
#
#   terraform init -backend-config=../../backend.hcl -backend-config="key=fleetpulse/prod/terraform.tfstate"
#   terraform apply

terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.0, < 7.0"
    }
    random = {
      source  = "hashicorp/random"
      version = ">= 3.6"
    }
  }

  backend "s3" {}
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = "fleetpulse"
      Environment = "prod"
      ManagedBy   = "terraform"
      Ticket      = "FTW-48"
    }
  }
}

data "terraform_remote_state" "shared" {
  backend = "s3"

  config = {
    bucket = var.state_bucket
    key    = "fleetpulse/shared/terraform.tfstate"
    region = var.aws_region
  }
}

locals {
  shared                = data.terraform_remote_state.shared.outputs
  internal_listener_arn = var.api_enabled ? try(local.shared.internal_listener_arn, null) : null
}

module "environment" {
  source = "../../modules/environment"

  env    = "prod"
  region = var.aws_region

  vpc_id                = local.shared.vpc_id
  public_subnet_ids     = local.shared.public_subnet_ids
  data_subnet_ids       = local.shared.data_subnet_ids
  alb_security_group_id = local.shared.alb_security_group_id
  https_listener_arn    = local.shared.https_listener_arn
  internal_listener_arn = local.internal_listener_arn

  hostnames          = ["grupo1prod.programacionwebuce.net"]
  http_hostnames     = ["grupo1prod.programacionwebuce.net"]
  redirect_hostnames = ["fleetpulse.systems", "www.fleetpulse.systems"]
  api_hostnames      = ["fleetpulse.systems"]
  listener_priority  = 10
  git_branch         = var.git_branch

  replicas              = var.replicas
  instance_type         = var.instance_type
  asg_health_check_type = var.asg_health_check_type

  images             = var.images
  dockerhub_username = var.dockerhub_username
  extra_env          = var.extra_env

  db_instance_class   = var.db_instance_class
  db_multi_az         = var.db_multi_az
  deletion_protection = var.deletion_protection
  redis_node_type     = var.redis_node_type
  redis_replicas      = var.redis_replicas
  dynamodb_pitr       = var.dynamodb_pitr

  mongo_mode          = var.mongo_mode
  mongo_ebs_encrypted = true
  atlas_mongodb_uri   = var.atlas_mongodb_uri
}

# Off until FTW-208 passes in QA (FTW-321).
module "api" {
  count  = var.api_enabled ? 1 : 0
  source = "../../modules/api"

  env                        = "prod"
  vpc_id                     = local.shared.vpc_id
  subnet_ids                 = local.shared.data_subnet_ids
  alb_security_group_id      = local.shared.alb_security_group_id
  alb_internal_listener_arn  = local.internal_listener_arn
  alb_internal_listener_port = try(local.shared.internal_listener_port, 8080)

  jwt_issuer    = "https://${module.environment.public_hostname}/auth/realms/fleetpulse"
  jwt_audiences = ["fleetpulse-web", "fleetpulse-app"]

  # No localhost in PROD. tauri.localhost is the installed app of Windows and Android.
  cors_allowed_origins = [
    "https://${module.environment.public_hostname}",
    "https://app.fleetpulse.systems",
    "http://tauri.localhost",
  ]
}

# Shared layer (FTW-48): what exists once for both environments.
#   - VPC across 3 AZs (modules/network)
#   - the single ALB with HTTP->HTTPS redirect and the HTTPS listener (modules/alb)
#   - the ACM certificate is looked up, not created: it was requested by hand
#     and validated with a CNAME at Name.com, where the DNS for
#     fleetpulse.systems lives.
#
# envs/qa and envs/prod read the outputs of this root through
# terraform_remote_state, so apply this root first.
#
#   terraform init -backend-config=../../backend.hcl -backend-config="key=fleetpulse/shared/terraform.tfstate"

terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.0, < 7.0"
    }
  }

  backend "s3" {}
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = "fleetpulse"
      Environment = "shared"
      ManagedBy   = "terraform"
      Ticket      = "FTW-48"
    }
  }
}

data "aws_acm_certificate" "site" {
  domain      = var.domain
  statuses    = ["ISSUED"]
  most_recent = true
}

module "network" {
  source = "../../modules/network"

  region      = var.aws_region
  name_prefix = "fleetpulse"
  vpc_cidr    = var.vpc_cidr
  az_count    = var.az_count
}

module "alb" {
  source = "../../modules/alb"

  name_prefix       = "fleetpulse"
  subnet_ids        = module.network.public_subnet_ids
  security_group_id = module.network.alb_security_group_id
  certificate_arn   = data.aws_acm_certificate.site.arn
}

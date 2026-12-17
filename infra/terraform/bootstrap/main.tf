# Bootstrap (FTW-48): the S3 bucket (versioned, KMS-encrypted, private) and DynamoDB table that hold the remote
# state of envs/shared, envs/qa and envs/prod. It has to exist before those
# roots can run `terraform init`, so this root keeps its own state locally
# (terraform.tfstate here is git-ignored). Run it once per AWS account:
#
#   cd infra/terraform/bootstrap
#   terraform init && terraform apply
#
# If the local state is lost, bring the two resources back with
# `terraform import` instead of creating them again.

terraform {
  required_version = ">= 1.10.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = ">= 5.0, < 7.0"
    }
  }
}

variable "aws_region" {
  description = "Region of the state bucket. Must match backend.hcl."
  type        = string
  default     = "us-east-1"
}

provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project   = "fleetpulse"
      ManagedBy = "terraform"
      Ticket    = "FTW-48"
    }
  }
}

data "aws_caller_identity" "current" {}

locals {
  state_bucket = "fleetpulse-terraform-state-${data.aws_caller_identity.current.account_id}"
}

# The state bucket is created with the AWS CLI instead of aws_s3_bucket: the
# Learner Lab organization SCP denies s3:GetBucketObjectLockConfiguration,
# which the aws_s3_bucket resource reads on every refresh. Every command is
# idempotent (create-bucket only runs when head-bucket fails). Needs the AWS
# CLI v2 and bash (Git Bash on Windows).
resource "terraform_data" "state_bucket" {
  input = local.state_bucket

  provisioner "local-exec" {
    interpreter = ["bash", "-c"]
    command     = <<-EOT
      set -euo pipefail
      B="${local.state_bucket}"
      aws s3api head-bucket --bucket "$B" 2>/dev/null || aws s3api create-bucket --bucket "$B" --region "${var.aws_region}"
      aws s3api put-bucket-versioning --bucket "$B" --versioning-configuration Status=Enabled
      aws s3api put-bucket-encryption --bucket "$B" --server-side-encryption-configuration '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"aws:kms"}}]}'
      aws s3api put-public-access-block --bucket "$B" --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
    EOT
  }
}

resource "aws_dynamodb_table" "locks" {
  name         = "fleetpulse-terraform-locks"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "LockID"

  attribute {
    name = "LockID"
    type = "S"
  }
}

output "state_bucket" {
  description = "Put this in infra/terraform/backend.hcl (bucket = ...)."
  value       = terraform_data.state_bucket.output
}

output "lock_table" {
  value = aws_dynamodb_table.locks.name
}

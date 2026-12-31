# Files of the web app (app/) and the customer page (track/), FTW-337 / ADR-027.
# fleetpulse-sync copies them from the Docker images, so the bucket can be deleted and filled again.
# The Learner Lab blocks CloudFront: Caddy reads the bucket through the S3 endpoint of the VPC.

data "aws_caller_identity" "current" {}

data "aws_vpc_endpoint" "s3" {
  vpc_id       = var.vpc_id
  service_name = "com.amazonaws.${var.region}.s3"
}

locals {
  frontend_bucket = "${local.name}-frontend-${data.aws_caller_identity.current.account_id}"

  # Caddy does not sign its requests: only our VPC can read, and nobody can list or write without a role.
  # S3 does not count a policy with a fixed VPC endpoint as public, so the public access block accepts it.
  frontend_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "ReadFromOurVpc"
      Effect    = "Allow"
      Principal = "*"
      Action    = "s3:GetObject"
      Resource  = ["arn:aws:s3:::${local.frontend_bucket}/app/*", "arn:aws:s3:::${local.frontend_bucket}/track/*"]
      Condition = { StringEquals = { "aws:SourceVpce" = data.aws_vpc_endpoint.s3.id } }
    }]
  })
}

# AWS CLI and not aws_s3_bucket, for the same reason as bootstrap/main.tf: the Learner Lab denies a
# read that the resource needs. `terraform destroy` does not delete the bucket.
resource "terraform_data" "frontend_bucket" {
  input            = local.frontend_bucket
  triggers_replace = [local.frontend_bucket, local.frontend_policy]

  provisioner "local-exec" {
    interpreter = ["bash", "-c"]
    command     = <<-EOT
      set -euo pipefail
      export AWS_DEFAULT_REGION="${var.region}"
      B="${local.frontend_bucket}"
      aws s3api head-bucket --bucket "$B" 2>/dev/null || aws s3api create-bucket --bucket "$B"
      aws s3api put-public-access-block --bucket "$B" --public-access-block-configuration BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true
      aws s3api put-bucket-policy --bucket "$B" --policy '${local.frontend_policy}'
    EOT
  }
}

# Starts the internal jobs of core-api from EventBridge (FTW-216).
# rule -> API destination (token from Keycloak) -> API Gateway -> core-api

data "aws_caller_identity" "current" {}

locals {
  name = "fleetpulse-${var.env}-pending-account-cleanup"
}

# EventBridge keeps the secret in its own Secrets Manager secret and asks for a new token when it needs one.
resource "aws_cloudwatch_event_connection" "keycloak" {
  name               = "fleetpulse-${var.env}-scheduler"
  authorization_type = "OAUTH_CLIENT_CREDENTIALS"

  auth_parameters {
    oauth {
      authorization_endpoint = "${var.jwt_issuer}/protocol/openid-connect/token"
      http_method            = "POST"

      client_parameters {
        client_id     = "fleetpulse-scheduler"
        client_secret = var.scheduler_secret
      }

      oauth_http_parameters {
        body {
          key             = "grant_type"
          value           = "client_credentials"
          is_value_secret = false
        }
      }
    }
  }
}

resource "aws_cloudwatch_event_api_destination" "cleanup" {
  name                             = local.name
  invocation_endpoint              = "${trimsuffix(var.api_invoke_url, "/")}/api/internal/jobs/pending-account-cleanup"
  http_method                      = "POST"
  invocation_rate_limit_per_second = 1
  connection_arn                   = aws_cloudwatch_event_connection.keycloak.arn
}

# 08:00 UTC is 03:00 in Guayaquil. The pattern lets a person start the job by hand (docs/specs/FTW-216.md, section 7).
resource "aws_cloudwatch_event_rule" "cleanup" {
  name                = local.name
  description         = "Deletes the sign-ups that were not paid in 7 days"
  schedule_expression = "cron(0 8 * * ? *)"
  event_pattern       = jsonencode({ source = ["fleetpulse.manual"], detail-type = ["pending-account-cleanup"] })
}

resource "aws_cloudwatch_event_target" "cleanup" {
  rule = aws_cloudwatch_event_rule.cleanup.name
  arn  = aws_cloudwatch_event_api_destination.cleanup.arn
  # The Learner Lab does not let us create roles. LabRole trusts events.amazonaws.com (FTW-205).
  role_arn = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:role/LabRole"

  # The job can run twice without harm, and it runs again the next day.
  retry_policy {
    maximum_event_age_in_seconds = 3600
    maximum_retry_attempts       = 5
  }
}

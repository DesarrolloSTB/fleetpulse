# API Gateway HTTP API module (FTW-206): replaces the Spring api-gateway edge
# with an Amazon API Gateway HTTP API, a Keycloak JWT authorizer and a private
# VPC Link integration to the internal ALB listener (FTW-209). Caddy behind the
# ALB splits traffic to core-api, gps-gateway and assistant.
#
# Important constraints documented in docs/specs/FTW-206.md and FTW-207.md:
# - AWS Learner Lab denies iam:CreateRole, so no IAM role is created here.
#   Access logs are not configured: not yet tried in the lab account.
# - CORS (FTW-207): cors_configuration answers the browsers, and API Gateway
#   replaces the CORS headers of the backend (core-api also answers CORS).
#   Because every route uses ANY, a route that catches OPTIONS with an authorizer
#   would refuse the tokenless preflight with 401, so the two private paths also
#   have an OPTIONS route without the authorizer (a method-specific route wins
#   over ANY for the same path).
# - Throttling values are requests per SECOND shared across ALL clients, unlike
#   Spring Cloud Gateway's requests per MINUTE per client/IMEI.
# - /ws and /ws/* stay on the ALB directly and are not part of this HTTP API.

locals {
  name = "fleetpulse-${var.env}"

  # Public paths mirror fleetpulse.gateway.security.public-paths in
  # apps/backend/services/api-gateway/src/main/resources/application.yml.
  # The two OPTIONS routes are the CORS preflight of the private ANY routes
  # (FTW-207): they carry no authorizer, so a tokenless preflight is not
  # refused with 401.
  routes = {
    api                 = { route_key = "ANY /api/{proxy+}", auth = true }
    api_preflight       = { route_key = "OPTIONS /api/{proxy+}", auth = false }
    assistant           = { route_key = "ANY /assistant/{proxy+}", auth = true }
    assistant_preflight = { route_key = "OPTIONS /assistant/{proxy+}", auth = false }
    docs                = { route_key = "GET /api/docs", auth = false }
    docs_files          = { route_key = "GET /api/docs/{proxy+}", auth = false }
    plans               = { route_key = "ANY /api/v1/plans", auth = false }
    signup              = { route_key = "ANY /api/v1/signup", auth = false }
    payments_webhook    = { route_key = "ANY /api/v1/webhooks/payments", auth = false }
    public              = { route_key = "ANY /api/public/{proxy+}", auth = false }
    osmand              = { route_key = "ANY /api/osmand", auth = false }
    osmand_proxy        = { route_key = "ANY /api/osmand/{proxy+}", auth = false }
    tracker             = { route_key = "ANY /api/v1/tracker/{proxy+}", auth = false }
    positions           = { route_key = "ANY /api/positions", auth = false }
  }
}

# -----------------------------------------------------------------------------
# VPC Link security group (egress only to the internal ALB listener) and the
# matching ingress rule on sg-alb so modules/alb does not depend on modules/api.
# -----------------------------------------------------------------------------

resource "aws_security_group" "vpc_link" {
  name_prefix = "${local.name}-vpc-link-"
  description = "FleetPulse ${var.env} API Gateway VPC Link: egress to internal ALB listener only"
  vpc_id      = var.vpc_id

  tags = { Name = "${local.name}-vpc-link" }

  lifecycle {
    create_before_destroy = true
  }
}

resource "aws_vpc_security_group_egress_rule" "vpc_link_to_alb" {
  security_group_id            = aws_security_group.vpc_link.id
  description                  = "Internal ALB listener from VPC Link"
  referenced_security_group_id = var.alb_security_group_id
  from_port                    = var.alb_internal_listener_port
  to_port                      = var.alb_internal_listener_port
  ip_protocol                  = "tcp"
}

resource "aws_vpc_security_group_ingress_rule" "alb_from_vpc_link" {
  security_group_id            = var.alb_security_group_id
  description                  = "API Gateway VPC Link (${var.env}) to internal listener"
  referenced_security_group_id = aws_security_group.vpc_link.id
  from_port                    = var.alb_internal_listener_port
  to_port                      = var.alb_internal_listener_port
  ip_protocol                  = "tcp"
}

resource "aws_apigatewayv2_vpc_link" "this" {
  name               = "${local.name}-vpc-link"
  subnet_ids         = var.subnet_ids
  security_group_ids = [aws_security_group.vpc_link.id]

  tags = { Name = "${local.name}-vpc-link" }
}

# -----------------------------------------------------------------------------
# HTTP API, JWT authorizer, private ALB integration, routes and $default stage.
# -----------------------------------------------------------------------------

resource "aws_apigatewayv2_api" "this" {
  name          = "${local.name}-api"
  protocol_type = "HTTP"

  # FTW-207: API Gateway answers the browsers. It replaces the CORS headers
  # that the backend (core-api) also sends, so this block is the single
  # source of truth for CORS through this API (docs/specs/FTW-207.md 3.4).
  cors_configuration {
    allow_credentials = var.cors_allow_credentials
    allow_headers     = var.cors_allow_headers
    allow_methods     = var.cors_allow_methods
    allow_origins     = var.cors_allowed_origins
    max_age           = var.cors_max_age
  }

  tags = { Name = "${local.name}-api" }
}

resource "aws_apigatewayv2_authorizer" "jwt" {
  api_id           = aws_apigatewayv2_api.this.id
  name             = "${local.name}-keycloak"
  authorizer_type  = "JWT"
  identity_sources = ["$request.header.Authorization"]

  jwt_configuration {
    issuer   = var.jwt_issuer
    audience = var.jwt_audiences
  }
}

resource "aws_apigatewayv2_integration" "alb" {
  api_id                 = aws_apigatewayv2_api.this.id
  integration_type       = "HTTP_PROXY"
  integration_method     = "ANY"
  connection_type        = "VPC_LINK"
  connection_id          = aws_apigatewayv2_vpc_link.this.id
  integration_uri        = var.alb_internal_listener_arn
  payload_format_version = "1.0"
}

resource "aws_apigatewayv2_route" "this" {
  for_each = local.routes

  api_id             = aws_apigatewayv2_api.this.id
  route_key          = each.value.route_key
  authorization_type = each.value.auth ? "JWT" : "NONE"
  authorizer_id      = each.value.auth ? aws_apigatewayv2_authorizer.jwt.id : null
  target             = "integrations/${aws_apigatewayv2_integration.alb.id}"
}

resource "aws_apigatewayv2_stage" "default" {
  api_id      = aws_apigatewayv2_api.this.id
  name        = "$default"
  auto_deploy = true

  default_route_settings {
    throttling_rate_limit  = var.default_throttling_rate_limit
    throttling_burst_limit = var.default_throttling_burst_limit
  }

  dynamic "route_settings" {
    for_each = var.route_throttling
    content {
      route_key              = aws_apigatewayv2_route.this[route_settings.key].route_key
      throttling_rate_limit  = route_settings.value.rate_limit
      throttling_burst_limit = route_settings.value.burst_limit
    }
  }

  depends_on = [aws_apigatewayv2_route.this]

  tags = { Name = "${local.name}-api-default" }
}

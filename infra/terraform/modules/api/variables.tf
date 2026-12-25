variable "env" {
  description = "Environment name (qa or prod), used as the fleetpulse-<env> prefix."
  type        = string
}

variable "vpc_id" {
  description = "VPC ID from envs/shared."
  type        = string
}

variable "subnet_ids" {
  description = "Subnets for the VPC Link ENIs (data subnets from envs/shared)."
  type        = list(string)
}

variable "alb_security_group_id" {
  description = "sg-alb ID from envs/shared; this module adds the VPC Link ingress rule to it."
  type        = string
}

variable "alb_internal_listener_arn" {
  description = "ARN of the internal ALB HTTP listener created by FTW-209."
  type        = string
}

variable "alb_internal_listener_port" {
  description = "TCP port of the internal ALB listener created by FTW-209."
  type        = number
  default     = 8080
}

variable "jwt_issuer" {
  description = "Keycloak OIDC realm issuer URL validated by the JWT authorizer."
  type        = string
}

variable "jwt_audiences" {
  description = "Keycloak client IDs accepted in the JWT aud claim, or in client_id when aud is missing."
  type        = list(string)
  default     = ["fleetpulse-web", "fleetpulse-app", "fleetpulse-scheduler"]
}

variable "default_throttling_rate_limit" {
  description = "Stage default steady-state requests per second across all clients combined."
  type        = number
  default     = 20
}

variable "default_throttling_burst_limit" {
  description = "Stage default burst limit across all clients combined."
  type        = number
  default     = 40
}

variable "route_throttling" {
  description = "Per-route throttling in requests per second shared across all clients (not per client/IMEI). Keys must match local.routes."
  type = map(object({
    rate_limit  = number
    burst_limit = number
  }))
  default = {
    signup       = { rate_limit = 5, burst_limit = 10 }
    public       = { rate_limit = 60, burst_limit = 120 }
    osmand       = { rate_limit = 60, burst_limit = 120 }
    osmand_proxy = { rate_limit = 60, burst_limit = 120 }
    tracker      = { rate_limit = 60, burst_limit = 120 }
    positions    = { rate_limit = 60, burst_limit = 120 }
    api          = { rate_limit = 60, burst_limit = 120 }
  }
}

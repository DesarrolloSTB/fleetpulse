variable "env" {
  type = string
}

variable "jwt_issuer" {
  description = "Public address of the Keycloak realm. EventBridge asks it for the token."
  type        = string
}

variable "scheduler_secret" {
  description = "Secret of the Keycloak client fleetpulse-scheduler (FTW-215)."
  type        = string
  sensitive   = true
}

variable "api_invoke_url" {
  description = "Address of the API Gateway of this environment."
  type        = string
}

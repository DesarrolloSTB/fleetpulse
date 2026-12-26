variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "state_bucket" {
  description = "Same bucket as backend.hcl; used to read the envs/shared state."
  type        = string
}

variable "git_branch" {
  description = "Branch the replicas deploy."
  type        = string
  default     = "test"
}

variable "replicas" {
  description = "EC2 replicas, one per AZ with 3."
  type        = number
  default     = 3
}

variable "instance_type" {
  type    = string
  default = "t3.medium"
}

variable "asg_health_check_type" {
  description = "EC2 until MONGODB_URI and the Docker Hub token are filled in SSM, then ELB."
  type        = string
  default     = "EC2"
}

variable "dockerhub_username" {
  type    = string
  default = "bnsampedro"
}

variable "images" {
  description = "Moving tags pushed by .github/workflows/deploy.yml on every push to test. Backend images go to bnsampedro/fleetpulsebackend and the frontend apps to bnsampedro/fleetpulsefrontend."
  type        = map(string)
  default = {
    CORE_API_IMAGE      = "docker.io/bnsampedro/fleetpulsebackend:core-api-qa"
    GPS_GATEWAY_IMAGE   = "docker.io/bnsampedro/fleetpulsebackend:gps-gateway-qa"
    API_GATEWAY_IMAGE   = "docker.io/bnsampedro/fleetpulsebackend:api-gateway-qa"
    ASSISTANT_IMAGE     = "docker.io/bnsampedro/fleetpulsebackend:assistant-qa"
    CMS_IMAGE           = "docker.io/bnsampedro/fleetpulsebackend:cms-qa"
    FLEET_APP_IMAGE     = "docker.io/bnsampedro/fleetpulsefrontend:fleet-app-qa"
    LANDING_IMAGE       = "docker.io/bnsampedro/fleetpulsefrontend:landing-app-qa"
    CUSTOMER_PAGE_IMAGE = "docker.io/bnsampedro/fleetpulsefrontend:customer-app-qa"
  }
}

variable "extra_env" {
  type = map(string)
  default = {
    RETENTION_DAYS_OVERRIDE = "14"
    # Starts cms + landing (FTW-126). Apply only after landing-app-qa and cms-qa exist on Docker Hub.
    COMPOSE_PROFILES = "web"
  }
}

variable "db_instance_class" {
  type    = string
  default = "db.t3.micro"
}

variable "db_multi_az" {
  type    = bool
  default = false
}

variable "deletion_protection" {
  type    = bool
  default = false
}

variable "redis_node_type" {
  type    = string
  default = "cache.t3.micro"
}

variable "redis_replicas" {
  type    = number
  default = 0
}

variable "dynamodb_pitr" {
  type    = bool
  default = false
}

variable "mongo_mode" {
  description = "ec2 (MongoDB instance created by Terraform) or atlas (atlas_mongodb_uri)."
  type        = string
  default     = "ec2"
}

variable "atlas_mongodb_uri" {
  description = "Only with mongo_mode = atlas. Set it in terraform.tfvars (git-ignored), never in this file."
  type        = string
  default     = ""
  sensitive   = true
}

variable "api_jwt_issuer" {
  description = "Keycloak OIDC issuer URL validated by the API Gateway JWT authorizer (FTW-206)."
  type        = string
  default     = "https://grupo1qa.programacionwebuce.net/auth/realms/fleetpulse"
}

variable "api_jwt_audiences" {
  description = "Keycloak client IDs accepted as JWT audiences by API Gateway (FTW-206)."
  type        = list(string)
  default     = ["fleetpulse-web", "fleetpulse-app", "fleetpulse-scheduler"]
}

# Origins of the API Gateway CORS configuration (FTW-207). The proof of each
# origin is in docs/specs/FTW-207.md section 3.2:
# - grupo1qa.programacionwebuce.net: the QA web (compose.qa.yaml CORS_ALLOWED_ORIGINS).
# - app.fleetpulse.systems: legacy web name, still in compose.qa.yaml.
# - tauri.localhost: the Tauri apps on Windows and Android (docs/devops/tauri.md).
#   tauri://localhost (Linux, macOS, iOS) is not here: API Gateway accepts only
#   http(s) origins (docs/specs/FTW-207.md section 8.6).
# - localhost:1420: the Tauri desktop dev server (compose.qa.yaml).
# - localhost:5173: the local Vite web; kept only because the ticket asks for
#   it (risk in docs/specs/FTW-207.md section 8.2). PROD lists no localhost.
variable "api_cors_allowed_origins" {
  description = "Browser origins allowed by the API Gateway CORS configuration in QA (FTW-207)."
  type        = list(string)
  default = [
    "https://grupo1qa.programacionwebuce.net",
    "https://app.fleetpulse.systems",
    "http://tauri.localhost",
    "http://localhost:1420",
    "http://localhost:5173",
  ]
}

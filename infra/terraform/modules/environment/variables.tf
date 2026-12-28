variable "env" {
  description = "Environment name: qa or prod."
  type        = string

  validation {
    condition     = contains(["qa", "prod"], var.env)
    error_message = "env must be qa or prod."
  }
}

variable "region" {
  type = string
}

# --- From envs/shared --------------------------------------------------------

variable "vpc_id" {
  type = string
}

variable "public_subnet_ids" {
  description = "Subnets of the replicas, one per AZ."
  type        = list(string)
}

variable "data_subnet_ids" {
  description = "Subnets of RDS and ElastiCache, one per AZ."
  type        = list(string)
}

variable "alb_security_group_id" {
  type = string
}

variable "https_listener_arn" {
  type = string
}

variable "internal_listener_arn" {
  description = "Listener of the API Gateway VPC Link. Its rule has no host, so only one environment can set it."
  type        = string
  default     = null
}

# --- Routing -----------------------------------------------------------------

variable "hostnames" {
  description = "Host headers routed to this environment. The first one is PUBLIC_HOSTNAME (Keycloak issuer, CORS, redirect URIs)."
  type        = list(string)
}

variable "redirect_hostnames" {
  description = "Host headers answered with a 302 to hostnames[0], e.g. www."
  type        = list(string)
  default     = []
}

variable "http_hostnames" {
  description = "Hosts served on port 80, because their Cloudflare connects to the ALB over HTTP."
  type        = list(string)
  default     = []
}

variable "api_hostnames" {
  description = "Redirected hosts whose API, login and WebSocket still answer (one host: a rule takes 5 values)."
  type        = list(string)
  default     = []
}

variable "listener_priority" {
  description = "Priority of the host rule on the HTTPS listener (the redirect rule uses priority + 1). Unique per environment."
  type        = number
}

# --- Replicas ----------------------------------------------------------------

variable "replicas" {
  description = "Number of EC2 replicas (min = max = desired). 3 spreads one per AZ."
  type        = number
  default     = 3
}

variable "instance_type" {
  description = "The whole stack (Keycloak + 4 Spring services + n8n + web) needs about 4 GB."
  type        = string
  default     = "t3.medium"
}

variable "root_volume_size" {
  type    = number
  default = 30
}

variable "instance_profile_name" {
  description = "Instance profile of the replicas. LabInstanceProfile in the AWS Learner Lab, which cannot create roles."
  type        = string
  default     = "LabInstanceProfile"
}

variable "asg_health_check_type" {
  description = "EC2 or ELB. Use ELB once MONGODB_URI and the Docker Hub token are set, so unhealthy replicas get replaced."
  type        = string
  default     = "EC2"
}

variable "repo_url" {
  description = "Public Git repository the replicas clone (compose files, Caddyfile, realm, schema)."
  type        = string
  default     = "https://github.com/DesarrolloSTB/fleetpulse.git"
}

variable "git_branch" {
  description = "Branch deployed to this environment: test for QA, main for PROD."
  type        = string
}

variable "images" {
  description = "Image variables read by compose.<env>.yaml (CORE_API_IMAGE, ...). Moving tags (<svc>-qa / <svc>-prod) let the replicas pick up each CI build."
  type        = map(string)
}

variable "dockerhub_username" {
  description = "Docker Hub account that owns the private image repository."
  type        = string
}

variable "extra_env" {
  description = "Additional plain .env entries for this environment (non-secret)."
  type        = map(string)
  default     = {}
}

# --- Data tier ---------------------------------------------------------------

variable "db_engine_version" {
  description = "PostgreSQL major version; RDS picks the latest minor."
  type        = string
  default     = "16"
}

variable "db_instance_class" {
  type    = string
  default = "db.t3.micro"
}

variable "db_allocated_storage" {
  type    = number
  default = 20
}

variable "db_multi_az" {
  description = "Standby in a second AZ with automatic failover (doubles the RDS cost)."
  type        = bool
  default     = false
}

variable "db_backup_retention_days" {
  description = "Days RDS keeps automated backups (free up to the size of the database)."
  type        = number
  default     = 7
}

variable "deletion_protection" {
  description = "Protects RDS from `destroy` and keeps a final snapshot. Off in the temporary Learner Lab account."
  type        = bool
  default     = false
}

variable "redis_node_type" {
  type    = string
  default = "cache.t3.micro"
}

variable "redis_replicas" {
  description = "Read replicas; > 0 turns on Multi-AZ automatic failover."
  type        = number
  default     = 0
}

variable "mongo_mode" {
  description = "ec2: a MongoDB instance per environment created here (mongo.tf). atlas: use atlas_mongodb_uri."
  type        = string
  default     = "ec2"

  validation {
    condition     = contains(["ec2", "atlas"], var.mongo_mode)
    error_message = "mongo_mode must be ec2 or atlas."
  }
}

variable "mongo_instance_type" {
  description = "Size of the MongoDB instance (WiredTiger cache is capped at 0.25 GB to fit a t3.micro)."
  type        = string
  default     = "t3.micro"
}

variable "mongo_volume_size" {
  description = "GB of the EBS volume holding /data/mongo."
  type        = number
  default     = 10
}

variable "mongo_ebs_encrypted" {
  description = "Encryption for both MongoDB disks. Changing this replaces the instance and data volume."
  type        = bool
  default     = false
}

variable "atlas_mongodb_uri" {
  description = "MongoDB Atlas connection string, only used when mongo_mode = atlas."
  type        = string
  default     = ""
  sensitive   = true
}

variable "dynamodb_pitr" {
  description = "Point-in-time recovery for the command audit table."
  type        = bool
  default     = false
}

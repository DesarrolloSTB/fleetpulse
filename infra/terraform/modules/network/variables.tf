variable "region" {
  description = "AWS region, used to name the gateway endpoints."
  type        = string
}

variable "name_prefix" {
  description = "Prefix for every resource name, e.g. fleetpulse."
  type        = string
}

variable "vpc_cidr" {
  description = "VPC CIDR. Subnets are /24 slices of it: public 0-2, data 20-22."
  type        = string
  default     = "10.20.0.0/16"
}

variable "az_count" {
  description = "Number of availability zones (3 for the target architecture; ALB and RDS need at least 2)."
  type        = number
  default     = 3

  validation {
    condition     = var.az_count >= 2 && var.az_count <= 3
    error_message = "az_count must be 2 or 3."
  }
}

variable "cloudflare_only" {
  description = "Restrict ALB HTTP/HTTPS ingress to Cloudflare IPv4/IPv6 ranges instead of 0.0.0.0/0."
  type        = bool
  default     = true
}

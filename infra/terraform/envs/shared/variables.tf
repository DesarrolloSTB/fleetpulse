variable "aws_region" {
  description = "Everything runs in us-east-1 (ACM certificates for CloudFront must live there, and the Learner Lab allows it)."
  type        = string
  default     = "us-east-1"
}

variable "domain" {
  description = "Apex domain of the ACM certificate (the certificate also covers *.domain)."
  type        = string
  default     = "fleetpulse.systems"
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "az_count" {
  type    = number
  default = 3
}

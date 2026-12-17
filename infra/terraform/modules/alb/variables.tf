variable "name_prefix" {
  type = string
}

variable "subnet_ids" {
  description = "Public subnets, one per AZ."
  type        = list(string)
}

variable "security_group_id" {
  description = "sg-alb from the network module."
  type        = string
}

variable "certificate_arn" {
  description = "ACM certificate (us-east-1) covering the apex and the wildcard."
  type        = string
}

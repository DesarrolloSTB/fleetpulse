output "vpc_id" {
  value = module.network.vpc_id
}

output "vpc_cidr" {
  value = module.network.vpc_cidr
}

output "public_subnet_ids" {
  value = module.network.public_subnet_ids
}

output "data_subnet_ids" {
  value = module.network.data_subnet_ids
}

output "alb_security_group_id" {
  value = module.network.alb_security_group_id
}

output "http_listener_arn" {
  value = module.alb.http_listener_arn
}

output "https_listener_arn" {
  value = module.alb.https_listener_arn
}

output "alb_dns_name" {
  description = "Target of the DNS records at Name.com: ANAME @, CNAME www, CNAME qa."
  value       = module.alb.alb_dns_name
}

output "certificate_arn" {
  value = data.aws_acm_certificate.site.arn
}

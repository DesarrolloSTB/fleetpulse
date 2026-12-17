# Cloudflare ALB ingress hardening (FTW-48): restrict HTTP/HTTPS on the shared
# ALB to Cloudflare's published proxy IPv4 and IPv6 ranges so direct requests to
# the *.elb.amazonaws.com hostname are dropped at the security group.
# Source: https://www.cloudflare.com/ips-v4 and https://www.cloudflare.com/ips-v6

locals {
  cloudflare_ipv4_cidrs = [
    "173.245.48.0/20",
    "103.21.244.0/22",
    "103.22.200.0/22",
    "103.31.4.0/22",
    "141.101.64.0/18",
    "108.162.192.0/18",
    "190.93.240.0/20",
    "188.114.96.0/20",
    "197.234.240.0/22",
    "198.41.128.0/17",
    "162.158.0.0/15",
    "104.16.0.0/13",
    "104.24.0.0/14",
    "172.64.0.0/13",
    "131.0.72.0/22",
  ]

  cloudflare_ipv6_cidrs = [
    "2400:cb00::/32",
    "2606:4700::/32",
    "2803:f800::/32",
    "2405:b500::/32",
    "2405:8100::/32",
    "2a06:98c0::/29",
    "2c0f:f248::/32",
  ]

  cloudflare_ports = ["80", "443"]

  cloudflare_ipv4_rules = var.cloudflare_only ? {
    for pair in setproduct(local.cloudflare_ports, local.cloudflare_ipv4_cidrs) :
    "${pair[0]}-${pair[1]}" => {
      port = tonumber(pair[0])
      cidr = pair[1]
    }
  } : {}

  cloudflare_ipv6_rules = var.cloudflare_only ? {
    for pair in setproduct(local.cloudflare_ports, local.cloudflare_ipv6_cidrs) :
    "${pair[0]}-${pair[1]}" => {
      port = tonumber(pair[0])
      cidr = pair[1]
    }
  } : {}
}

resource "aws_vpc_security_group_ingress_rule" "alb_cloudflare_ipv4" {
  for_each = local.cloudflare_ipv4_rules

  security_group_id = aws_security_group.alb.id
  description       = "Port ${each.value.port} from Cloudflare IPv4 ${each.value.cidr}"
  cidr_ipv4         = each.value.cidr
  from_port         = each.value.port
  to_port           = each.value.port
  ip_protocol       = "tcp"
}

resource "aws_vpc_security_group_ingress_rule" "alb_cloudflare_ipv6" {
  for_each = local.cloudflare_ipv6_rules

  security_group_id = aws_security_group.alb.id
  description       = "Port ${each.value.port} from Cloudflare IPv6 ${each.value.cidr}"
  cidr_ipv6         = each.value.cidr
  from_port         = each.value.port
  to_port           = each.value.port
  ip_protocol       = "tcp"
}

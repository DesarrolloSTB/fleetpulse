output "alb_arn" {
  value = aws_lb.this.arn
}

output "alb_dns_name" {
  description = "Point the DNS records (apex ANAME, www and qa CNAME) at this name."
  value       = aws_lb.this.dns_name
}

output "alb_zone_id" {
  value = aws_lb.this.zone_id
}

output "https_listener_arn" {
  value = aws_lb_listener.https.arn
}

output "internal_listener_arn" {
  value = aws_lb_listener.internal.arn
}

output "internal_listener_port" {
  value = aws_lb_listener.internal.port
}

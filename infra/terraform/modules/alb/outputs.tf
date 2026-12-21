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

output "http_listener_arn" {
  value = aws_lb_listener.http.arn
}

output "https_listener_arn" {
  value = aws_lb_listener.https.arn
}

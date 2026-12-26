output "api_id" {
  description = "ID of the API Gateway HTTP API."
  value       = aws_apigatewayv2_api.this.id
}

output "invoke_url" {
  description = "Default stage invoke URL of the API Gateway HTTP API."
  value       = aws_apigatewayv2_stage.default.invoke_url
}

output "vpc_link_security_group_id" {
  description = "Security group ID attached to the API Gateway VPC Link."
  value       = aws_security_group.vpc_link.id
}

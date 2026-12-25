output "public_url" {
  value = "https://${module.environment.public_hostname}"
}

output "asg_name" {
  value = module.environment.asg_name
}

output "gps_public_ip" {
  value = module.environment.gps_public_ip
}

output "rds_address" {
  value = module.environment.rds_address
}

output "redis_address" {
  value = module.environment.redis_address
}

output "vector_sync_queue_url" {
  value = module.environment.vector_sync_queue_url
}

output "command_audit_table" {
  value = module.environment.command_audit_table
}

output "ssm_env_path" {
  value = module.environment.ssm_env_path
}

output "manual_parameters" {
  value = module.environment.manual_parameters
}

output "mongo_private_ip" {
  value = module.environment.mongo_private_ip
}

output "api_id" {
  value = one(module.api[*].api_id)
}

output "api_invoke_url" {
  value = one(module.api[*].invoke_url)
}

output "api_vpc_link_security_group_id" {
  value = one(module.api[*].vpc_link_security_group_id)
}

output "api_invoke_url" {
  description = "URL de invocación de API Gateway"
  value       = module.cinemahub.api_invoke_url
}

output "api_gateway_id" {
  description = "ID de API Gateway"
  value       = module.cinemahub.api_gateway_id
}

output "api_gateway_endpoint" {
  description = "Endpoint base de API Gateway"
  value       = module.cinemahub.api_gateway_endpoint
}

output "frontend_cloudfront_domain" {
  description = "Dominio CloudFront del frontend"
  value       = module.cinemahub.frontend_cloudfront_domain
}

output "frontend_bucket_name" {
  description = "Bucket del frontend"
  value       = module.cinemahub.frontend_bucket_name
}

output "cognito_user_pool_id" {
  description = "ID del User Pool"
  value       = module.cinemahub.cognito_user_pool_id
}

output "cognito_user_pool_client_id" {
  description = "ID público del App Client"
  value       = module.cinemahub.cognito_user_pool_client_id
}

output "cognito_issuer_url" {
  description = "Issuer URL del User Pool"
  value       = module.cinemahub.cognito_issuer_url
}

output "backup_vault_arn" {
  description = "ARN del vault de AWS Backup"
  value       = module.cinemahub.backup_vault_arn
}

output "backup_plan_id" {
  description = "ID del plan de backups"
  value       = module.cinemahub.backup_plan_id
}

output "elasticache_primary_endpoint" {
  description = "Endpoint principal de ElastiCache"
  value       = module.cinemahub.elasticache_primary_endpoint
}

output "elasticache_reader_endpoint" {
  description = "Endpoint de lectura de ElastiCache"
  value       = module.cinemahub.elasticache_reader_endpoint
}

output "rds_proxy_endpoint" {
  description = "Endpoint del RDS Proxy"
  value       = module.cinemahub.rds_proxy_endpoint
}

output "rds_endpoint" {
  description = "Endpoint de RDS"
  value       = module.cinemahub.rds_endpoint
}

output "rds_secret_arn" {
  description = "ARN del secreto de RDS en Secrets Manager"
  value       = module.cinemahub.rds_secret_arn
}

output "rds_subnet_group_name" {
  description = "Nombre del subnet group de RDS"
  value       = module.cinemahub.rds_subnet_group_name
}

output "frontend_route53_name_servers" {
  description = "Name servers de la zona Route 53"
  value       = module.cinemahub.frontend_route53_name_servers
}

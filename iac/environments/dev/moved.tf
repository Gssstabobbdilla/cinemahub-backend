# Keeps the existing dev S3 state while moving its resources beneath module.cinemahub.
moved {
  from = aws_cloudwatch_log_group.api_access
  to   = module.cinemahub.aws_cloudwatch_log_group.api_access
}

moved {
  from = aws_apigatewayv2_authorizer.cognito
  to   = module.cinemahub.aws_apigatewayv2_authorizer.cognito
}

moved {
  from = aws_apigatewayv2_api.cinemahub
  to   = module.cinemahub.aws_apigatewayv2_api.cinemahub
}

moved {
  from = aws_apigatewayv2_integration.consultar_cartelera
  to   = module.cinemahub.aws_apigatewayv2_integration.consultar_cartelera
}

moved {
  from = aws_apigatewayv2_integration.core_routes
  to   = module.cinemahub.aws_apigatewayv2_integration.core_routes
}

moved {
  from = aws_apigatewayv2_route.core_routes
  to   = module.cinemahub.aws_apigatewayv2_route.core_routes
}

moved {
  from = aws_lambda_permission.allow_apigateway_core
  to   = module.cinemahub.aws_lambda_permission.allow_apigateway_core
}

moved {
  from = aws_apigatewayv2_route.health
  to   = module.cinemahub.aws_apigatewayv2_route.health
}

moved {
  from = aws_apigatewayv2_stage.default
  to   = module.cinemahub.aws_apigatewayv2_stage.default
}

moved {
  from = aws_backup_vault.cinemahub
  to   = module.cinemahub.aws_backup_vault.cinemahub
}

moved {
  from = aws_backup_plan.cinemahub
  to   = module.cinemahub.aws_backup_plan.cinemahub
}

moved {
  from = aws_iam_role.backup
  to   = module.cinemahub.aws_iam_role.backup
}

moved {
  from = aws_iam_role_policy_attachment.backup
  to   = module.cinemahub.aws_iam_role_policy_attachment.backup
}

moved {
  from = aws_backup_selection.cinemahub_rds
  to   = module.cinemahub.aws_backup_selection.cinemahub_rds
}

moved {
  from = aws_cognito_user_pool.cinemahub
  to   = module.cinemahub.aws_cognito_user_pool.cinemahub
}

moved {
  from = aws_cognito_user_pool_client.cinemahub_web
  to   = module.cinemahub.aws_cognito_user_pool_client.cinemahub_web
}

moved {
  from = aws_cognito_user_group.user
  to   = module.cinemahub.aws_cognito_user_group.user
}

moved {
  from = aws_cognito_user_group.admin
  to   = module.cinemahub.aws_cognito_user_group.admin
}

moved {
  from = aws_elasticache_subnet_group.cinemahub
  to   = module.cinemahub.aws_elasticache_subnet_group.cinemahub
}

moved {
  from = aws_security_group.elasticache
  to   = module.cinemahub.aws_security_group.elasticache
}

moved {
  from = aws_vpc_security_group_ingress_rule.elasticache_from_lambda
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.elasticache_from_lambda
}

moved {
  from = aws_elasticache_replication_group.cinemahub
  to   = module.cinemahub.aws_elasticache_replication_group.cinemahub
}

moved {
  from = aws_vpc_security_group_egress_rule.lambda_to_elasticache
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.lambda_to_elasticache
}

moved {
  from = aws_cloudfront_origin_access_control.frontend
  to   = module.cinemahub.aws_cloudfront_origin_access_control.frontend
}

moved {
  from = aws_cloudfront_function.api_prefix_rewrite
  to   = module.cinemahub.aws_cloudfront_function.api_prefix_rewrite
}

moved {
  from = aws_cloudfront_function.frontend_spa_router
  to   = module.cinemahub.aws_cloudfront_function.frontend_spa_router
}

moved {
  from = aws_cloudfront_distribution.frontend
  to   = module.cinemahub.aws_cloudfront_distribution.frontend
}

moved {
  from = aws_s3_bucket_policy.frontend_cloudfront
  to   = module.cinemahub.aws_s3_bucket_policy.frontend_cloudfront
}

moved {
  from = aws_s3_bucket.frontend
  to   = module.cinemahub.aws_s3_bucket.frontend
}

moved {
  from = aws_s3_bucket_public_access_block.frontend
  to   = module.cinemahub.aws_s3_bucket_public_access_block.frontend
}

moved {
  from = aws_s3_bucket_ownership_controls.frontend
  to   = module.cinemahub.aws_s3_bucket_ownership_controls.frontend
}

moved {
  from = aws_s3_bucket_versioning.frontend
  to   = module.cinemahub.aws_s3_bucket_versioning.frontend
}

moved {
  from = aws_s3_bucket_server_side_encryption_configuration.frontend
  to   = module.cinemahub.aws_s3_bucket_server_side_encryption_configuration.frontend
}

moved {
  from = aws_wafv2_web_acl.frontend
  to   = module.cinemahub.aws_wafv2_web_acl.frontend
}

moved {
  from = aws_internet_gateway.cinemahub
  to   = module.cinemahub.aws_internet_gateway.cinemahub
}

moved {
  from = aws_kms_key.logs_cmk
  to   = module.cinemahub.aws_kms_key.logs_cmk
}

moved {
  from = aws_kms_alias.logs_cmk
  to   = module.cinemahub.aws_kms_alias.logs_cmk
}

moved {
  from = aws_lambda_function.admin_catalog
  to   = module.cinemahub.aws_lambda_function.admin_catalog
}

moved {
  from = aws_lambda_function.agregar_producto_orden
  to   = module.cinemahub.aws_lambda_function.agregar_producto_orden
}

moved {
  from = aws_lambda_function.buscar_funciones
  to   = module.cinemahub.aws_lambda_function.buscar_funciones
}

moved {
  from = aws_iam_role_policy.lambda_assign_cognito_user_group
  to   = module.cinemahub.aws_iam_role_policy.lambda_assign_cognito_user_group
}

moved {
  from = aws_lambda_function.consultar_asientos
  to   = module.cinemahub.aws_lambda_function.consultar_asientos
}

moved {
  from = aws_lambda_function.consultar_asientos_reserva
  to   = module.cinemahub.aws_lambda_function.consultar_asientos_reserva
}

moved {
  from = aws_lambda_function.consultar_cartelera
  to   = module.cinemahub.aws_lambda_function.consultar_cartelera
}

moved {
  from = aws_lambda_function.consultar_funcion
  to   = module.cinemahub.aws_lambda_function.consultar_funcion
}

moved {
  from = aws_lambda_function.consultar_orden
  to   = module.cinemahub.aws_lambda_function.consultar_orden
}

moved {
  from = aws_lambda_function.consultar_productos
  to   = module.cinemahub.aws_lambda_function.consultar_productos
}

moved {
  from = aws_lambda_function.consultar_reserva
  to   = module.cinemahub.aws_lambda_function.consultar_reserva
}

moved {
  from = aws_lambda_function.consultar_reservas
  to   = module.cinemahub.aws_lambda_function.consultar_reservas
}

moved {
  from = aws_lambda_function.crear_orden
  to   = module.cinemahub.aws_lambda_function.crear_orden
}

moved {
  from = aws_vpc_security_group_egress_rule.lambda_to_rds
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.lambda_to_rds
}

moved {
  from = aws_iam_role.lambda_execution
  to   = module.cinemahub.aws_iam_role.lambda_execution
}

moved {
  from = aws_lambda_function.expirar_reservas
  to   = module.cinemahub.aws_lambda_function.expirar_reservas
}

moved {
  from = aws_cloudwatch_event_rule.expirar_reservas
  to   = module.cinemahub.aws_cloudwatch_event_rule.expirar_reservas
}

moved {
  from = aws_cloudwatch_event_target.expirar_reservas
  to   = module.cinemahub.aws_cloudwatch_event_target.expirar_reservas
}

moved {
  from = aws_lambda_permission.eventbridge_expirar_reservas
  to   = module.cinemahub.aws_lambda_permission.eventbridge_expirar_reservas
}

moved {
  from = aws_lambda_function.liberar_asientos
  to   = module.cinemahub.aws_lambda_function.liberar_asientos
}

moved {
  from = aws_lambda_permission.allow_apigateway_health
  to   = module.cinemahub.aws_lambda_permission.allow_apigateway_health
}

moved {
  from = aws_lambda_function.realizar_pago
  to   = module.cinemahub.aws_lambda_function.realizar_pago
}

moved {
  from = aws_lambda_function.registrar_reserva
  to   = module.cinemahub.aws_lambda_function.registrar_reserva
}

moved {
  from = aws_lambda_function.reservar_asientos
  to   = module.cinemahub.aws_lambda_function.reservar_asientos
}

moved {
  from = aws_iam_role_policy.lambda_read_rds_secret
  to   = module.cinemahub.aws_iam_role_policy.lambda_read_rds_secret
}

moved {
  from = aws_security_group.lambda
  to   = module.cinemahub.aws_security_group.lambda
}

moved {
  from = aws_signer_signing_profile.lambda
  to   = module.cinemahub.aws_signer_signing_profile.lambda
}

moved {
  from = aws_lambda_code_signing_config.this
  to   = module.cinemahub.aws_lambda_code_signing_config.this
}

moved {
  from = aws_sqs_queue.lambda_dlq
  to   = module.cinemahub.aws_sqs_queue.lambda_dlq
}

moved {
  from = aws_iam_role_policy.lambda_dlq_send
  to   = module.cinemahub.aws_iam_role_policy.lambda_dlq_send
}

moved {
  from = aws_lambda_function.sincronizar_usuario
  to   = module.cinemahub.aws_lambda_function.sincronizar_usuario
}

moved {
  from = aws_iam_role_policy_attachment.lambda_vpc_access
  to   = module.cinemahub.aws_iam_role_policy_attachment.lambda_vpc_access
}

moved {
  from = aws_eip.nat
  to   = module.cinemahub.aws_eip.nat
}

moved {
  from = aws_nat_gateway.public
  to   = module.cinemahub.aws_nat_gateway.public
}

moved {
  from = aws_cloudwatch_log_group.lambda
  to   = module.cinemahub.aws_cloudwatch_log_group.lambda
}

moved {
  from = aws_sqs_queue.notifications
  to   = module.cinemahub.aws_sqs_queue.notifications
}

moved {
  from = aws_iam_role_policy.lambda_send_reservation_notifications
  to   = module.cinemahub.aws_iam_role_policy.lambda_send_reservation_notifications
}

moved {
  from = aws_iam_role.notifications
  to   = module.cinemahub.aws_iam_role.notifications
}

moved {
  from = aws_iam_role_policy.notifications_access
  to   = module.cinemahub.aws_iam_role_policy.notifications_access
}

moved {
  from = aws_lambda_function.notificaciones
  to   = module.cinemahub.aws_lambda_function.notificaciones
}

moved {
  from = aws_lambda_event_source_mapping.reservation_notifications
  to   = module.cinemahub.aws_lambda_event_source_mapping.reservation_notifications
}

moved {
  from = aws_ses_domain_identity.notifications
  to   = module.cinemahub.aws_ses_domain_identity.notifications
}

moved {
  from = aws_route53_record.ses_verification
  to   = module.cinemahub.aws_route53_record.ses_verification
}

moved {
  from = aws_ses_domain_dkim.notifications
  to   = module.cinemahub.aws_ses_domain_dkim.notifications
}

moved {
  from = aws_route53_record.ses_dkim
  to   = module.cinemahub.aws_route53_record.ses_dkim
}

moved {
  from = aws_ses_domain_identity_verification.notifications
  to   = module.cinemahub.aws_ses_domain_identity_verification.notifications
}

moved {
  from = aws_sns_topic.operations_alerts
  to   = module.cinemahub.aws_sns_topic.operations_alerts
}

moved {
  from = aws_sns_topic_policy.operations_alerts
  to   = module.cinemahub.aws_sns_topic_policy.operations_alerts
}

moved {
  from = aws_sns_topic_subscription.operations_email
  to   = module.cinemahub.aws_sns_topic_subscription.operations_email
}

moved {
  from = aws_cloudwatch_log_metric_filter.notification_enqueue_failures
  to   = module.cinemahub.aws_cloudwatch_log_metric_filter.notification_enqueue_failures
}

moved {
  from = aws_cloudwatch_metric_alarm.api_5xx
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.api_5xx
}

moved {
  from = aws_cloudwatch_metric_alarm.notification_enqueue_failures
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.notification_enqueue_failures
}

moved {
  from = aws_cloudwatch_metric_alarm.notification_lambda_errors
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.notification_lambda_errors
}

moved {
  from = aws_cloudwatch_metric_alarm.notification_queue_age
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.notification_queue_age
}

moved {
  from = aws_cloudwatch_metric_alarm.rds_cpu_high
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.rds_cpu_high
}

moved {
  from = aws_cloudwatch_metric_alarm.rds_storage_low
  to   = module.cinemahub.aws_cloudwatch_metric_alarm.rds_storage_low
}

moved {
  from = aws_route_table.private
  to   = module.cinemahub.aws_route_table.private
}

moved {
  from = aws_route.private_nat
  to   = module.cinemahub.aws_route.private_nat
}

moved {
  from = aws_route_table_association.private
  to   = module.cinemahub.aws_route_table_association.private
}

moved {
  from = aws_route.public_internet
  to   = module.cinemahub.aws_route.public_internet
}

moved {
  from = aws_route_table_association.public_a
  to   = module.cinemahub.aws_route_table_association.public_a
}

moved {
  from = aws_route_table_association.public_b
  to   = module.cinemahub.aws_route_table_association.public_b
}

moved {
  from = aws_route_table.public
  to   = module.cinemahub.aws_route_table.public
}

moved {
  from = aws_db_parameter_group.cinemahub_pg
  to   = module.cinemahub.aws_db_parameter_group.cinemahub_pg
}

moved {
  from = aws_iam_role.rds_enhanced_monitoring
  to   = module.cinemahub.aws_iam_role.rds_enhanced_monitoring
}

moved {
  from = aws_iam_role_policy_attachment.rds_enhanced_monitoring
  to   = module.cinemahub.aws_iam_role_policy_attachment.rds_enhanced_monitoring
}

moved {
  from = aws_db_instance.cinemahub
  to   = module.cinemahub.aws_db_instance.cinemahub
}

moved {
  from = aws_security_group.rds_proxy
  to   = module.cinemahub.aws_security_group.rds_proxy
}

moved {
  from = aws_vpc_security_group_ingress_rule.rds_proxy_from_lambda
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.rds_proxy_from_lambda
}

moved {
  from = aws_vpc_security_group_egress_rule.rds_proxy_to_database
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.rds_proxy_to_database
}

moved {
  from = aws_vpc_security_group_ingress_rule.rds_from_proxy
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.rds_from_proxy
}

moved {
  from = aws_iam_role.rds_proxy
  to   = module.cinemahub.aws_iam_role.rds_proxy
}

moved {
  from = aws_iam_role_policy.rds_proxy_read_secret
  to   = module.cinemahub.aws_iam_role_policy.rds_proxy_read_secret
}

moved {
  from = aws_db_proxy.cinemahub
  to   = module.cinemahub.aws_db_proxy.cinemahub
}

moved {
  from = aws_db_proxy_default_target_group.cinemahub
  to   = module.cinemahub.aws_db_proxy_default_target_group.cinemahub
}

moved {
  from = aws_db_proxy_target.cinemahub
  to   = module.cinemahub.aws_db_proxy_target.cinemahub
}

moved {
  from = aws_security_group.rds
  to   = module.cinemahub.aws_security_group.rds
}

moved {
  from = aws_db_subnet_group.cinemahub
  to   = module.cinemahub.aws_db_subnet_group.cinemahub
}

moved {
  from = aws_acm_certificate.frontend
  to   = module.cinemahub.aws_acm_certificate.frontend
}

moved {
  from = aws_route53_record.certificate_validation
  to   = module.cinemahub.aws_route53_record.certificate_validation
}

moved {
  from = aws_acm_certificate_validation.frontend
  to   = module.cinemahub.aws_acm_certificate_validation.frontend
}

moved {
  from = aws_route53_record.frontend_ipv4
  to   = module.cinemahub.aws_route53_record.frontend_ipv4
}

moved {
  from = aws_route53_record.frontend_ipv6
  to   = module.cinemahub.aws_route53_record.frontend_ipv6
}

moved {
  from = aws_subnet.public
  to   = module.cinemahub.aws_subnet.public
}

moved {
  from = aws_subnet.private
  to   = module.cinemahub.aws_subnet.private
}

moved {
  from = aws_vpc.cinemahub
  to   = module.cinemahub.aws_vpc.cinemahub
}

moved {
  from = aws_cloudwatch_log_group.vpc_flow_logs
  to   = module.cinemahub.aws_cloudwatch_log_group.vpc_flow_logs
}

moved {
  from = aws_iam_role.vpc_flow_logs
  to   = module.cinemahub.aws_iam_role.vpc_flow_logs
}

moved {
  from = aws_iam_role_policy.vpc_flow_logs
  to   = module.cinemahub.aws_iam_role_policy.vpc_flow_logs
}

moved {
  from = aws_flow_log.cinemahub
  to   = module.cinemahub.aws_flow_log.cinemahub
}

moved {
  from = aws_default_security_group.default
  to   = module.cinemahub.aws_default_security_group.default
}

moved {
  from = aws_security_group.lambda_cognito
  to   = module.cinemahub.aws_security_group.lambda_cognito
}

moved {
  from = aws_security_group.vpce_cognito
  to   = module.cinemahub.aws_security_group.vpce_cognito
}

moved {
  from = aws_vpc_security_group_egress_rule.lambda_to_vpce_cognito
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.lambda_to_vpce_cognito
}

moved {
  from = aws_vpc_security_group_ingress_rule.vpce_cognito_from_lambda
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.vpce_cognito_from_lambda
}

moved {
  from = aws_vpc_endpoint.cognito_idp
  to   = module.cinemahub.aws_vpc_endpoint.cognito_idp
}

moved {
  from = aws_security_group.vpce_secretsmanager
  to   = module.cinemahub.aws_security_group.vpce_secretsmanager
}

moved {
  from = aws_vpc_security_group_ingress_rule.vpce_from_lambda
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.vpce_from_lambda
}

moved {
  from = aws_vpc_security_group_egress_rule.lambda_to_vpce_secretsmanager
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.lambda_to_vpce_secretsmanager
}

moved {
  from = aws_vpc_endpoint.secretsmanager
  to   = module.cinemahub.aws_vpc_endpoint.secretsmanager
}

moved {
  from = aws_security_group.vpce_sqs
  to   = module.cinemahub.aws_security_group.vpce_sqs
}

moved {
  from = aws_vpc_security_group_ingress_rule.vpce_sqs_from_lambda
  to   = module.cinemahub.aws_vpc_security_group_ingress_rule.vpce_sqs_from_lambda
}

moved {
  from = aws_vpc_security_group_egress_rule.lambda_to_vpce_sqs
  to   = module.cinemahub.aws_vpc_security_group_egress_rule.lambda_to_vpce_sqs
}

moved {
  from = aws_vpc_endpoint.sqs
  to   = module.cinemahub.aws_vpc_endpoint.sqs
}


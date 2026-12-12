locals {
  admin_lambda_handlers = {
    "consultar-cines"           = "com.cinemahub.cinemahub.lambda.cinema.ConsultarCinesAdminHandler::handleRequest"
    "crear-cine"                = "com.cinemahub.cinemahub.lambda.cinema.CrearCineAdminHandler::handleRequest"
    "crear-sala"                = "com.cinemahub.cinemahub.lambda.cinema.CrearSalaAdminHandler::handleRequest"
    "consultar-salas"           = "com.cinemahub.cinemahub.lambda.cinema.ConsultarSalasAdminHandler::handleRequest"
    "crear-funcion"             = "com.cinemahub.cinemahub.lambda.showtime.CrearFuncionAdminHandler::handleRequest"
    "cancelar-funcion"          = "com.cinemahub.cinemahub.lambda.showtime.CancelarFuncionAdminHandler::handleRequest"
    "consultar-clasificaciones" = "com.cinemahub.cinemahub.lambda.movie.ConsultarClasificacionesAdminHandler::handleRequest"
    "categorias-producto"       = "com.cinemahub.cinemahub.lambda.product.AdministrarCategoriasProductoHandler::handleRequest"
    "crear-pelicula"            = "com.cinemahub.cinemahub.lambda.movie.CrearPeliculaAdminHandler::handleRequest"
    "crear-producto"            = "com.cinemahub.cinemahub.lambda.product.CrearProductoAdminHandler::handleRequest"
    "promociones"               = "com.cinemahub.cinemahub.lambda.promotion.AdministrarPromocionesHandler::handleRequest"
  }
}

resource "aws_lambda_function" "admin_catalog" {
  code_signing_config_arn = local.dev_code_signing_arn

  for_each = local.admin_lambda_handlers

  function_name    = "${var.project_name}-${local.env}-admin-${each.key}"
  role             = aws_iam_role.lambda_execution.arn
  handler          = each.value
  runtime          = "java21"
  filename         = local.java_lambda_package_path
  source_code_hash = local.java_lambda_package_hash
  memory_size      = max(var.lambda_memory_size, 512)
  timeout          = max(var.lambda_timeout, 30)
  kms_key_arn      = aws_kms_key.logs_cmk.arn

  tracing_config {
    mode = "Active"
  }

  vpc_config {
    subnet_ids         = aws_subnet.private[*].id
    security_group_ids = [aws_security_group.lambda.id, aws_security_group.lambda_cognito.id]
  }

  dead_letter_config {
    target_arn = aws_sqs_queue.lambda_dlq.arn
  }

  environment {
    variables = merge(
      {
        DB_HOST              = aws_db_proxy.cinemahub.endpoint
        DB_PORT              = tostring(var.db_port)
        DB_NAME              = var.db_name
        DB_SECRET_ARN        = aws_db_instance.cinemahub.master_user_secret[0].secret_arn
        COGNITO_USER_POOL_ID = aws_cognito_user_pool.cinemahub.id
      },
      each.key == "crear-pelicula" ? {
        REDIS_HOST = aws_elasticache_replication_group.cinemahub.primary_endpoint_address
        REDIS_PORT = "6379"
      } : {}
    )
  }

  depends_on = [
    aws_iam_role_policy_attachment.lambda_vpc_access,
    aws_iam_role_policy.lambda_read_rds_secret,
    aws_iam_role_policy.lambda_assign_cognito_user_group,
    aws_vpc_endpoint.cognito_idp,
  ]

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-admin-${each.key}"
  })
}

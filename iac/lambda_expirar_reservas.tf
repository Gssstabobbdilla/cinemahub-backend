resource "aws_lambda_function" "expirar_reservas" {
  function_name    = "${var.project_name}-${local.env}-expirar-reservas"
  role             = aws_iam_role.lambda_execution.arn
  handler          = "com.cinemahub.cinemahub.lambda.reservation.ExpirarReservasHandler::handleRequest"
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
    security_group_ids = [aws_security_group.lambda.id]
  }

  dead_letter_config {
    target_arn = aws_sqs_queue.lambda_dlq.arn
  }

  environment {
    variables = {
      DB_HOST       = aws_db_proxy.cinemahub.endpoint
      DB_PORT       = tostring(var.db_port)
      DB_NAME       = var.db_name
      DB_SECRET_ARN = aws_db_instance.cinemahub.master_user_secret[0].secret_arn
    }
  }

  depends_on = [
    aws_iam_role_policy_attachment.lambda_vpc_access,
    aws_iam_role_policy.lambda_read_rds_secret
  ]

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-expirar-reservas"
  })
}

resource "aws_cloudwatch_event_rule" "expirar_reservas" {
  name                = "${var.project_name}-${local.env}-expirar-reservas"
  description         = "Ejecuta la liberación de reservas vencidas cada minuto"
  schedule_expression = "rate(1 minute)"
  state               = "ENABLED"
}

resource "aws_cloudwatch_event_target" "expirar_reservas" {
  rule       = aws_cloudwatch_event_rule.expirar_reservas.name
  target_id  = "expirar-reservas-lambda"
  arn        = aws_lambda_function.expirar_reservas.arn
  depends_on = [aws_lambda_permission.eventbridge_expirar_reservas]

  retry_policy {
    maximum_event_age_in_seconds = 3600
    maximum_retry_attempts       = 2
  }
}

resource "aws_lambda_permission" "eventbridge_expirar_reservas" {
  statement_id  = "AllowEventBridgeReservationExpiration"
  action        = "lambda:InvokeFunction"
  function_name = aws_lambda_function.expirar_reservas.function_name
  principal     = "events.amazonaws.com"
  source_arn    = aws_cloudwatch_event_rule.expirar_reservas.arn
}

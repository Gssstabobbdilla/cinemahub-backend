resource "aws_lambda_function" "realizar_pago" {
  function_name    = "${var.project_name}-${local.env}-realizar-pago"
  role             = aws_iam_role.lambda_execution.arn
  handler          = "com.cinemahub.cinemahub.lambda.order.RealizarPagoHandler::handleRequest"
  runtime          = "java21"
  filename         = local.java_lambda_package_path
  source_code_hash = local.java_lambda_package_hash
  memory_size      = var.lambda_memory_size
  timeout          = var.lambda_timeout
  #  reserved_concurrent_executions = 5
  #  code_signing_config_arn        = aws_lambda_code_signing_config.this.arn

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
  kms_key_arn = aws_kms_key.logs_cmk.arn
  environment {
    variables = {
      DB_HOST                    = aws_db_proxy.cinemahub.endpoint
      DB_PORT                    = tostring(var.db_port)
      DB_NAME                    = var.db_name
      DB_SECRET_ARN              = aws_db_instance.cinemahub.master_user_secret[0].secret_arn
      PAYMENT_SIMULATION_OUTCOME = upper(var.payment_simulation_outcome)
    }
  }

  depends_on = [aws_iam_role_policy_attachment.lambda_vpc_access]

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-realizar-pago"
  })
}
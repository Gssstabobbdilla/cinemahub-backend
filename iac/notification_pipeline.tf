locals {
  lambda_function_names = merge(
    {
      "agregar-producto-orden"     = "${var.project_name}-${local.env}-agregar-producto-orden"
      "buscar-funciones"           = "${var.project_name}-${local.env}-buscar-funciones"
      "consultar-asientos"         = "${var.project_name}-${local.env}-consultar-asientos"
      "consultar-asientos-reserva" = "${var.project_name}-${local.env}-consultar-asientos-reserva"
      "consultar-cartelera"        = "${var.project_name}-${local.env}-consultar-cartelera"
      "consultar-funcion"          = "${var.project_name}-${local.env}-consultar-funcion"
      "consultar-orden"            = "${var.project_name}-${local.env}-consultar-orden"
      "consultar-productos"        = "${var.project_name}-${local.env}-consultar-productos"
      "consultar-reserva"          = "${var.project_name}-${local.env}-consultar-reserva"
      "consultar-reservas"         = "${var.project_name}-${local.env}-consultar-reservas"
      "crear-orden"                = "${var.project_name}-${local.env}-crear-orden"
      "liberar-asientos"           = "${var.project_name}-${local.env}-liberar-asientos"
      "registrar-reserva"          = "${var.project_name}-${local.env}-registrar-reserva"
      "realizar-pago"              = "${var.project_name}-${local.env}-realizar-pago"
      "reservar-asientos"          = "${var.project_name}-${local.env}-reservar-asientos"
      "sincronizar-usuario"        = "${var.project_name}-${local.env}-sincronizar-usuario"
      "notificaciones"             = "${var.project_name}-${local.env}-notificaciones"
    },
    { for key, _ in local.admin_lambda_handlers : "admin-${key}" => "${var.project_name}-${local.env}-admin-${key}" }
  )

  existing_lambda_log_groups = toset([
    "admin-categorias-producto",
    "admin-consultar-cines",
    "admin-consultar-clasificaciones",
    "admin-consultar-salas",
    "admin-crear-cine",
    "admin-crear-funcion",
    "admin-crear-pelicula",
    "admin-crear-producto",
    "admin-crear-sala",
    "admin-promociones",
    "buscar-funciones",
    "consultar-asientos",
    "consultar-asientos-reserva",
    "consultar-cartelera",
    "consultar-funcion",
    "consultar-orden",
    "consultar-productos",
    "consultar-reservas",
    "crear-orden",
    "realizar-pago",
    "registrar-reserva",
    "sincronizar-usuario"
  ])
}

# Importa los grupos que Lambda ya creó y establece retención/cifrado sin borrarlos.
import {
  for_each = local.existing_lambda_log_groups
  to       = aws_cloudwatch_log_group.lambda[each.value]
  id       = "/aws/lambda/${local.lambda_function_names[each.value]}"
}

resource "aws_cloudwatch_log_group" "lambda" {
  for_each          = local.lambda_function_names
  name              = "/aws/lambda/${each.value}"
  retention_in_days = 90
  kms_key_id        = aws_kms_key.logs_cmk.arn

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-${each.key}-logs"
  })
}

resource "aws_sqs_queue" "notifications" {
  name                       = "${var.project_name}-${local.env}-reservation-notifications"
  kms_master_key_id          = aws_kms_key.logs_cmk.arn
  visibility_timeout_seconds = 180
  message_retention_seconds  = 345600
  receive_wait_time_seconds  = 20
  redrive_policy = jsonencode({
    deadLetterTargetArn = aws_sqs_queue.lambda_dlq.arn
    maxReceiveCount     = 5
  })

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-reservation-notifications"
  })
}

resource "aws_iam_role_policy" "lambda_send_reservation_notifications" {
  name = "${var.project_name}-${local.env}-lambda-send-reservation-notifications"
  role = aws_iam_role.lambda_execution.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "SendReservationNotice"
        Effect   = "Allow"
        Action   = ["sqs:SendMessage"]
        Resource = aws_sqs_queue.notifications.arn
      },
      {
        Sid      = "EncryptReservationNotice"
        Effect   = "Allow"
        Action   = ["kms:Decrypt", "kms:GenerateDataKey"]
        Resource = aws_kms_key.logs_cmk.arn
      }
    ]
  })
}

resource "aws_iam_role" "notifications" {
  name = "${var.project_name}-${local.env}-notifications-lambda-role"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect    = "Allow"
      Principal = { Service = "lambda.amazonaws.com" }
      Action    = "sts:AssumeRole"
    }]
  })

  tags = local.common_tags
}

resource "aws_iam_role_policy" "notifications_access" {
  name = "${var.project_name}-${local.env}-notifications-access"
  role = aws_iam_role.notifications.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid      = "ConsumeReservationNotifications"
        Effect   = "Allow"
        Action   = ["sqs:ReceiveMessage", "sqs:DeleteMessage", "sqs:GetQueueAttributes"]
        Resource = aws_sqs_queue.notifications.arn
      },
      {
        Sid      = "DecryptNotificationQueue"
        Effect   = "Allow"
        Action   = ["kms:Decrypt"]
        Resource = aws_kms_key.logs_cmk.arn
      },
      {
        Sid      = "SendCustomerEmail"
        Effect   = "Allow"
        Action   = ["ses:SendEmail"]
        Resource = var.frontend_domain_name == "" ? "*" : aws_ses_domain_identity.notifications[0].arn
      },
      {
        Sid      = "WriteNotificationLogs"
        Effect   = "Allow"
        Action   = ["logs:CreateLogStream", "logs:PutLogEvents"]
        Resource = "${aws_cloudwatch_log_group.lambda["notificaciones"].arn}:*"
      }
    ]
  })
}

resource "aws_lambda_function" "notificaciones" {
  function_name                  = "${var.project_name}-${local.env}-notificaciones"
  role                           = aws_iam_role.notifications.arn
  handler                        = "com.cinemahub.cinemahub.lambda.notification.NotificarReservaHandler::handleRequest"
  runtime                        = "java21"
  filename                       = local.java_lambda_package_path
  source_code_hash               = local.java_lambda_package_hash
  memory_size                    = 512
  timeout                        = 30
  kms_key_arn                    = aws_kms_key.logs_cmk.arn

  environment {
    variables = {
      SES_FROM_EMAIL        = var.notification_sender_email
      NOTIFICATIONS_ENABLED = tostring(var.reservation_email_notifications_enabled)
    }
  }

  depends_on = [
    aws_iam_role_policy.notifications_access,
    aws_ses_domain_identity_verification.notifications
  ]

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-notificaciones"
  })
}

resource "aws_lambda_event_source_mapping" "reservation_notifications" {
  event_source_arn                   = aws_sqs_queue.notifications.arn
  function_name                      = aws_lambda_function.notificaciones.arn
  enabled                            = var.reservation_email_notifications_enabled
  batch_size                         = 5
  maximum_batching_window_in_seconds = 5
  function_response_types            = ["ReportBatchItemFailures"]

  scaling_config {
    maximum_concurrency = 5
  }
}

resource "aws_ses_domain_identity" "notifications" {
  count  = var.frontend_domain_name == "" ? 0 : 1
  domain = var.frontend_domain_name
}

resource "aws_route53_record" "ses_verification" {
  count           = var.frontend_domain_name == "" ? 0 : 1
  zone_id         = data.aws_route53_zone.frontend[0].zone_id
  name            = "_amazonses.${var.frontend_domain_name}"
  type            = "TXT"
  ttl             = 600
  records         = [aws_ses_domain_identity.notifications[0].verification_token]
  allow_overwrite = true
}

resource "aws_ses_domain_dkim" "notifications" {
  count  = var.frontend_domain_name == "" ? 0 : 1
  domain = aws_ses_domain_identity.notifications[0].domain
}

resource "aws_route53_record" "ses_dkim" {
  for_each = var.frontend_domain_name == "" ? toset([]) : toset(["0", "1", "2"])

  zone_id         = data.aws_route53_zone.frontend[0].zone_id
  name            = "${aws_ses_domain_dkim.notifications[0].dkim_tokens[tonumber(each.value)]}._domainkey.${var.frontend_domain_name}"
  type            = "CNAME"
  ttl             = 600
  records         = ["${aws_ses_domain_dkim.notifications[0].dkim_tokens[tonumber(each.value)]}.dkim.amazonses.com"]
  allow_overwrite = true
}

resource "aws_ses_domain_identity_verification" "notifications" {
  count  = var.frontend_domain_name == "" ? 0 : 1
  domain = aws_ses_domain_identity.notifications[0].id

  depends_on = [aws_route53_record.ses_verification, aws_route53_record.ses_dkim]
}

resource "aws_sns_topic" "operations_alerts" {
  name = "${var.project_name}-${local.env}-operations-alerts"
  tags = local.common_tags
}

resource "aws_sns_topic_policy" "operations_alerts" {
  arn = aws_sns_topic.operations_alerts.arn
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowCloudWatchAlarmsToPublish"
      Effect    = "Allow"
      Principal = { Service = "cloudwatch.amazonaws.com" }
      Action    = "sns:Publish"
      Resource  = aws_sns_topic.operations_alerts.arn
      Condition = {
        StringEquals = { "aws:SourceAccount" = data.aws_caller_identity.current.account_id }
        ArnLike      = { "aws:SourceArn" = "arn:aws:cloudwatch:${var.aws_region}:${data.aws_caller_identity.current.account_id}:alarm:${var.project_name}-${local.env}-*" }
      }
    }]
  })
}

resource "aws_sns_topic_subscription" "operations_email" {
  count     = var.operations_alert_email == "" ? 0 : 1
  topic_arn = aws_sns_topic.operations_alerts.arn
  protocol  = "email"
  endpoint  = var.operations_alert_email
}

resource "aws_cloudwatch_log_metric_filter" "notification_enqueue_failures" {
  name           = "${var.project_name}-${local.env}-notification-enqueue-failures"
  log_group_name = aws_cloudwatch_log_group.lambda["registrar-reserva"].name
  pattern        = "NOTIFICATION_ENQUEUE_FAILED"

  metric_transformation {
    name      = "NotificationEnqueueFailures"
    namespace = "CinemaHub/Notifications"
    value     = "1"
  }
}

resource "aws_cloudwatch_metric_alarm" "api_5xx" {
  alarm_name          = "${var.project_name}-${local.env}-api-5xx"
  alarm_description   = "Al menos tres errores 5xx en API Gateway durante cinco minutos"
  namespace           = "AWS/ApiGateway"
  metric_name         = "5xx"
  dimensions          = { ApiId = aws_apigatewayv2_api.cinemahub.id, Stage = "$default" }
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 3
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

resource "aws_cloudwatch_metric_alarm" "notification_enqueue_failures" {
  alarm_name          = "${var.project_name}-${local.env}-notification-enqueue-failures"
  alarm_description   = "No se pudo poner en SQS un aviso después de registrar una reserva"
  namespace           = "CinemaHub/Notifications"
  metric_name         = "NotificationEnqueueFailures"
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 0
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

resource "aws_cloudwatch_metric_alarm" "notification_lambda_errors" {
  alarm_name          = "${var.project_name}-${local.env}-notifications-lambda-errors"
  alarm_description   = "La Lambda de notificaciones tuvo tres o más errores en cinco minutos"
  namespace           = "AWS/Lambda"
  metric_name         = "Errors"
  dimensions          = { FunctionName = aws_lambda_function.notificaciones.function_name }
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 3
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

resource "aws_cloudwatch_metric_alarm" "notification_queue_age" {
  alarm_name          = "${var.project_name}-${local.env}-notification-queue-age"
  alarm_description   = "Hay avisos pendientes en SQS desde hace más de cinco minutos"
  namespace           = "AWS/SQS"
  metric_name         = "ApproximateAgeOfOldestMessage"
  dimensions          = { QueueName = aws_sqs_queue.notifications.name }
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 2
  threshold           = 300
  comparison_operator = "GreaterThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

resource "aws_cloudwatch_metric_alarm" "rds_cpu_high" {
  alarm_name          = "${var.project_name}-${local.env}-rds-cpu-high"
  alarm_description   = "CPU de RDS superior al 85 por ciento durante quince minutos"
  namespace           = "AWS/RDS"
  metric_name         = "CPUUtilization"
  dimensions          = { DBInstanceIdentifier = aws_db_instance.cinemahub.identifier }
  statistic           = "Average"
  period              = 300
  evaluation_periods  = 3
  threshold           = 85
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

resource "aws_cloudwatch_metric_alarm" "rds_storage_low" {
  alarm_name          = "${var.project_name}-${local.env}-rds-storage-low"
  alarm_description   = "Quedan menos de 2 GB de almacenamiento disponible en RDS"
  namespace           = "AWS/RDS"
  metric_name         = "FreeStorageSpace"
  dimensions          = { DBInstanceIdentifier = aws_db_instance.cinemahub.identifier }
  statistic           = "Minimum"
  period              = 300
  evaluation_periods  = 2
  threshold           = 2147483648
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.operations_alerts.arn]

  tags = local.common_tags
}

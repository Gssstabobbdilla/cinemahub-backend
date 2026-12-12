resource "aws_signer_signing_profile" "lambda" {
  platform_id = "AWSLambda-SHA384-ECDSA"
  tags        = local.common_tags
}

resource "aws_lambda_code_signing_config" "this" {
  allowed_publishers {
    signing_profile_version_arns = [aws_signer_signing_profile.lambda.version_arn]
  }
  policies {
    untrusted_artifact_on_deployment = "Enforce"
  }
}

# En dev, advertir sobre paquetes sin firma sin bloquear el despliegue.
# Usar Enforce cuando el pipeline entregue artefactos firmados.
resource "aws_lambda_code_signing_config" "dev_audit" {
  count = local.env == "dev" ? 1 : 0

  allowed_publishers {
    signing_profile_version_arns = [aws_signer_signing_profile.lambda.version_arn]
  }

  policies {
    untrusted_artifact_on_deployment = "Warn"
  }
}

locals {
  dev_code_signing_arn = local.env == "dev" ? aws_lambda_code_signing_config.dev_audit[0].arn : null
}

resource "aws_sqs_queue" "lambda_dlq" {
  name              = "${var.project_name}-${local.env}-lambda-dlq"
  kms_master_key_id = aws_kms_key.logs_cmk.arn
  redrive_allow_policy = jsonencode({
    redrivePermission = "byQueue"
    sourceQueueArns = [
      "arn:aws:sqs:${var.aws_region}:${data.aws_caller_identity.current.account_id}:${var.project_name}-${local.env}-reservation-notifications"
    ]
  })
  tags = local.common_tags
}

resource "aws_iam_role_policy" "lambda_dlq_send" {
  name = "${var.project_name}-${local.env}-lambda-dlq-send"
  role = aws_iam_role.lambda_execution.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["sqs:SendMessage"]
      Resource = aws_sqs_queue.lambda_dlq.arn
    }]
  })
}

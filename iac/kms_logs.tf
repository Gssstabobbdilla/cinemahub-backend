data "aws_caller_identity" "current" {}

resource "aws_kms_key" "logs_cmk" {
  description             = "CMK para cifrado de logs CloudWatch, SQS DLQ y Performance Insights de CinemaHub"
  deletion_window_in_days = 7
  enable_key_rotation     = true

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "EnableRootAccountPermissions"
        Effect = "Allow"
        Principal = {
          AWS = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:root"
        }
        Action   = "kms:*"
        Resource = "*"
      },
      {
        Sid    = "AllowCloudWatchLogsAndServices"
        Effect = "Allow"
        Principal = {
          Service = [
            "logs.${var.aws_region}.amazonaws.com",
            "sqs.amazonaws.com",
            "rds.amazonaws.com"
          ]
        }
        Action = [
          "kms:Encrypt*",
          "kms:Decrypt*",
          "kms:ReEncrypt*",
          "kms:GenerateDataKey*",
          "kms:Describe*"
        ]
        Resource = "*"
      },
      {
        Sid    = "AllowEncryptionForOperationsAlerts"
        Effect = "Allow"
        Principal = {
          Service = ["cloudwatch.amazonaws.com", "sns.amazonaws.com"]
        }
        Action   = ["kms:Decrypt", "kms:GenerateDataKey*"]
        Resource = "*"
        Condition = {
          StringEquals = {
            "kms:EncryptionContext:aws:sns:topicArn" = "arn:aws:sns:${var.aws_region}:${data.aws_caller_identity.current.account_id}:${local.operations_alerts_topic_name}"
          }
        }
      },
      {
        Sid    = "AllowCloudFrontToReadEncryptedFrontend"
        Effect = "Allow"
        Principal = {
          Service = "cloudfront.amazonaws.com"
        }
        Action   = ["kms:Decrypt", "kms:GenerateDataKey"]
        Resource = "*"
        Condition = {
          ArnLike = {
            # El bucket limita GetObject a la distribución exacta, sin generar un ciclo entre CloudFront y KMS.
            "AWS:SourceArn" = "arn:aws:cloudfront::${data.aws_caller_identity.current.account_id}:distribution/*"
          }
          StringLike = {
            "kms:EncryptionContext:aws:s3:arn" = [aws_s3_bucket.frontend.arn, "${aws_s3_bucket.frontend.arn}/*"]
          }
        }
      }
    ]
  })

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-logs-cmk"
  })
}

resource "aws_kms_alias" "logs_cmk" {
  name          = "alias/${var.project_name}-${local.env}-logs-cmk"
  target_key_id = aws_kms_key.logs_cmk.key_id
}

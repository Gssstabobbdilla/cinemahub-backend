resource "aws_security_group" "vpce_sqs" {
  name        = "${var.project_name}-${local.env}-vpce-sqs-sg"
  description = "Permite HTTPS desde Lambda hacia el endpoint privado de SQS"
  vpc_id      = aws_vpc.cinemahub.id

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-sqs-sg"
  })
}

resource "aws_vpc_security_group_ingress_rule" "vpce_sqs_from_lambda" {
  security_group_id            = aws_security_group.vpce_sqs.id
  referenced_security_group_id = aws_security_group.lambda.id
  from_port                    = 443
  to_port                      = 443
  ip_protocol                  = "tcp"
  description                  = "Permite HTTPS desde Lambda al endpoint privado de SQS"

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-sqs-from-lambda"
  })
}

resource "aws_vpc_security_group_egress_rule" "lambda_to_vpce_sqs" {
  security_group_id            = aws_security_group.lambda.id
  referenced_security_group_id = aws_security_group.vpce_sqs.id
  from_port                    = 443
  to_port                      = 443
  ip_protocol                  = "tcp"
  description                  = "Permite a Lambda usar SQS por el endpoint privado"

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-lambda-to-vpce-sqs"
  })
}

resource "aws_vpc_endpoint" "sqs" {
  vpc_id              = aws_vpc.cinemahub.id
  service_name        = "com.amazonaws.${var.aws_region}.sqs"
  vpc_endpoint_type   = "Interface"
  subnet_ids          = aws_subnet.private[*].id
  security_group_ids  = [aws_security_group.vpce_sqs.id]
  private_dns_enabled = true

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowLambdaNotificationAndDeadLetterMessages"
      Effect    = "Allow"
      Principal = "*"
      Action    = ["sqs:SendMessage"]
      Resource  = [aws_sqs_queue.notifications.arn, aws_sqs_queue.lambda_dlq.arn]
    }]
  })

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-sqs"
  })
}

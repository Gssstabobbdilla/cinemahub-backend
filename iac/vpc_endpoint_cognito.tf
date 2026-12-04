resource "aws_security_group" "lambda_cognito" {
  name        = "${var.project_name}-${local.env}-lambda-cognito-egress-sg"
  description = "Permite a la Lambda de sincronizacion llegar solo al endpoint privado de Cognito"
  vpc_id      = aws_vpc.cinemahub.id

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-lambda-cognito-egress-sg"
  })
}

resource "aws_security_group" "vpce_cognito" {
  name        = "${var.project_name}-${local.env}-vpce-cognito-sg"
  description = "Permite HTTPS desde la Lambda de sincronizacion al endpoint privado de Cognito"
  vpc_id      = aws_vpc.cinemahub.id

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-cognito-sg"
  })
}

resource "aws_vpc_security_group_egress_rule" "lambda_to_vpce_cognito" {
  security_group_id            = aws_security_group.lambda_cognito.id
  referenced_security_group_id = aws_security_group.vpce_cognito.id
  from_port                    = 443
  to_port                      = 443
  ip_protocol                  = "tcp"
  description                  = "Permite solo HTTPS desde sincronizar-usuario hacia el endpoint Cognito"

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-lambda-to-vpce-cognito"
  })
}

resource "aws_vpc_security_group_ingress_rule" "vpce_cognito_from_lambda" {
  security_group_id            = aws_security_group.vpce_cognito.id
  referenced_security_group_id = aws_security_group.lambda_cognito.id
  from_port                    = 443
  to_port                      = 443
  ip_protocol                  = "tcp"
  description                  = "Permite solo HTTPS desde sincronizar-usuario"

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-cognito-from-lambda"
  })
}

resource "aws_vpc_endpoint" "cognito_idp" {
  vpc_id              = aws_vpc.cinemahub.id
  service_name        = "com.amazonaws.${var.aws_region}.cognito-idp"
  vpc_endpoint_type   = "Interface"
  subnet_ids          = aws_subnet.private[*].id
  security_group_ids  = [aws_security_group.vpce_cognito.id]
  private_dns_enabled = true

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Sid       = "AllowLambdaToManageAndVerifyUserGroups"
      Effect    = "Allow"
      # La condición limita el acceso al ARN del rol que usa la Lambda.
      # Principal debe ser amplio para aplicar esta condición al endpoint.
      Principal = "*"
      Action = [
        "cognito-idp:AdminAddUserToGroup",
        "cognito-idp:AdminListGroupsForUser",
        "cognito-idp:ListUsers"
      ]
      Resource = aws_cognito_user_pool.cinemahub.arn
      Condition = {
        ArnEquals = {
          "aws:PrincipalArn" = aws_iam_role.lambda_execution.arn
        }
      }
    }]
  })

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-vpce-cognito-idp"
  })
}

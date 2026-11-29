resource "aws_vpc_security_group_egress_rule" "lambda_to_elasticache" {
  security_group_id            = aws_security_group.lambda.id
  referenced_security_group_id = aws_security_group.elasticache.id
  from_port                    = 6379
  to_port                      = 6379
  ip_protocol                  = "tcp"
  description                  = "Conexion Lambda a ElastiCache Redis"

  tags = merge(local.common_tags, {
    Name = "${var.project_name}-${local.env}-lambda-to-elasticache"
  })
}

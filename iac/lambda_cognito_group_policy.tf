resource "aws_iam_role_policy" "lambda_assign_cognito_user_group" {
  name = "${var.project_name}-${local.env}-lambda-assign-cognito-user-group"
  role = aws_iam_role.lambda_execution.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["cognito-idp:AdminAddUserToGroup", "cognito-idp:AdminListGroupsForUser", "cognito-idp:ListUsers"]
      Resource = aws_cognito_user_pool.cinemahub.arn
    }]
  })
}

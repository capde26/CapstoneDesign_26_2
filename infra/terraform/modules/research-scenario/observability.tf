resource "aws_cloudwatch_log_group" "api_access" {
  name              = "/capstone/${var.environment}/api-access"
  retention_in_days = 30
}

resource "aws_cloudwatch_log_group" "backend" {
  name              = "/capstone/${var.environment}/backend"
  retention_in_days = 30
}

# The Docker daemon uses the EC2 instance role. It may only write app streams.
resource "aws_iam_role_policy" "backend_logs" {
  name = "${local.network_name}-backend-logs"
  role = aws_iam_role.backend.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["logs:CreateLogStream", "logs:PutLogEvents"]
      Resource = "${aws_cloudwatch_log_group.backend.arn}:log-stream:*"
    }]
  })
}

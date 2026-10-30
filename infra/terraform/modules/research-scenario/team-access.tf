# Inline group policy avoids attaching more managed policies to member users.
resource "aws_iam_group" "operator" {
  name = "${local.network_name}-operator"
}
resource "aws_iam_user_group_membership" "operator" {
  user   = var.team_user
  groups = [aws_iam_group.operator.name]
}
resource "aws_iam_group_policy" "operator" {
  name  = "scenario-operator"
  group = aws_iam_group.operator.name
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = concat([
      { Effect = "Allow", Action = ["ssm:StartSession"], Resource = [aws_instance.backend.arn, "arn:aws:ssm:${var.aws_region}:${var.account_id}:document/SSM-SessionManagerRunShell", "arn:aws:ssm:${var.aws_region}::document/AWS-StartInteractiveCommand"] },
      { Effect = "Allow", Action = ["ssm:SendCommand"], Resource = [aws_instance.backend.arn, "arn:aws:ssm:${var.aws_region}::document/AWS-RunShellScript"] },
      { Effect = "Allow", Action = ["ssm:GetCommandInvocation"], Resource = "*" },
      { Effect = "Allow", Action = ["ssm:ResumeSession", "ssm:TerminateSession", "ssmmessages:OpenDataChannel"], Resource = ["arn:aws:ssm:${var.aws_region}:${var.account_id}:session/$${aws:username}-*", "arn:aws:ssm:${var.aws_region}:${var.account_id}:session/$${aws:userid}-*"] },
      { Effect = "Allow", Action = ["ssm:DescribeInstanceInformation", "ssm:DescribeSessions", "ssm:GetConnectionStatus", "ssm:DescribeInstanceProperties", "ec2:DescribeInstances", "ec2:DescribeInstanceStatus"], Resource = "*" },
      { Effect = "Allow", Action = ["s3:ListBucket", "s3:GetBucketVersioning", "s3:GetEncryptionConfiguration"], Resource = aws_s3_bucket.photos.arn },
      { Effect = "Allow", Action = ["s3:GetObject", "s3:GetObjectVersion", "s3:PutObject", "s3:DeleteObject"], Resource = "${aws_s3_bucket.photos.arn}/*" },
      { Effect = "Allow", Action = ["dynamodb:DescribeTable", "dynamodb:DescribeContinuousBackups", "dynamodb:GetItem", "dynamodb:PutItem", "dynamodb:UpdateItem", "dynamodb:DeleteItem", "dynamodb:Scan", "dynamodb:BatchGetItem", "dynamodb:Query"], Resource = [aws_dynamodb_table.folders.arn, aws_dynamodb_table.photos.arn, "${aws_dynamodb_table.photos.arn}/index/*"] },
      { Effect = "Allow", Action = ["logs:DescribeLogStreams", "logs:GetLogEvents", "logs:FilterLogEvents"], Resource = ["${aws_cloudwatch_log_group.backend.arn}:*", "${aws_cloudwatch_log_group.api_access.arn}:*"] }
      ], var.environment == "research-a" ? [
      { Effect = "Allow", Action = ["ec2:ModifyInstanceMetadataOptions"], Resource = aws_instance.backend.arn }
      ] : [], var.environment == "research-b" ? [
      { Effect = "Allow", Action = ["s3:PutEncryptionConfiguration"], Resource = aws_s3_bucket.photos.arn }
      ] : [], var.environment == "research-c" ? [
      { Effect = "Allow", Action = ["apigateway:GET", "apigateway:PATCH", "apigateway:PUT", "apigateway:POST", "apigateway:DELETE", "apigateway:TagResource"], Resource = ["arn:aws:apigateway:${var.aws_region}::/apis/${aws_apigatewayv2_api.backend.id}", "arn:aws:apigateway:${var.aws_region}::/apis/${aws_apigatewayv2_api.backend.id}/*"] }
    ] : [])
  })
}

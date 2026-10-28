locals {
  research_archiver_name = "${local.network_name}-ddb-stream-archive"
  research_stream_arns = var.enable_research_data_protection ? {
    folders = aws_dynamodb_table.folders.stream_arn
    photos  = aws_dynamodb_table.photos.stream_arn
  } : {}
}

data "archive_file" "research_ddb_stream_archiver" {
  type        = "zip"
  source_file = "${path.module}/lambda/ddb_stream_archiver.py"
  output_path = "${path.module}/.terraform/research-ddb-stream-archiver.zip"
}

resource "aws_cloudwatch_log_group" "research_ddb_stream_archiver" {
  count = var.enable_research_data_protection ? 1 : 0

  name              = "/aws/lambda/${local.research_archiver_name}"
  retention_in_days = 90
}

resource "aws_sqs_queue" "research_ddb_stream_archiver_dlq" {
  count = var.enable_research_data_protection ? 1 : 0

  name                      = "${local.research_archiver_name}-failures"
  message_retention_seconds = 1209600
  sqs_managed_sse_enabled   = true
}

data "aws_iam_policy_document" "research_ddb_stream_archiver_assume_role" {
  count = var.enable_research_data_protection ? 1 : 0

  statement {
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["lambda.amazonaws.com"]
    }

    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [data.aws_caller_identity.current.account_id]
    }

    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = ["arn:aws:lambda:${var.aws_region}:${data.aws_caller_identity.current.account_id}:function:${local.research_archiver_name}"]
    }
  }
}

resource "aws_iam_role" "research_ddb_stream_archiver" {
  count = var.enable_research_data_protection ? 1 : 0

  name               = local.research_archiver_name
  assume_role_policy = data.aws_iam_policy_document.research_ddb_stream_archiver_assume_role[0].json
}

resource "aws_iam_role_policy" "research_ddb_stream_archiver" {
  count = var.enable_research_data_protection ? 1 : 0

  name = "${local.research_archiver_name}-write-audit"
  role = aws_iam_role.research_ddb_stream_archiver[0].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Sid    = "ReadResearchTableStreams"
        Effect = "Allow"
        Action = [
          "dynamodb:DescribeStream",
          "dynamodb:GetRecords",
          "dynamodb:GetShardIterator",
        ]
        Resource = [
          "${aws_dynamodb_table.folders.arn}/stream/*",
          "${aws_dynamodb_table.photos.arn}/stream/*",
        ]
      },
      {
        Sid      = "ListStreamsForEventSourceMapping"
        Effect   = "Allow"
        Action   = ["dynamodb:ListStreams"]
        Resource = "*"
      },
      {
        Sid      = "ArchiveResearchChanges"
        Effect   = "Allow"
        Action   = ["s3:PutObject"]
        Resource = "${aws_s3_bucket.storage["audit_logs"].arn}/dynamodb-streams/*"
      },
      {
        Sid      = "RetainFailedArchiveBatches"
        Effect   = "Allow"
        Action   = ["sqs:SendMessage"]
        Resource = aws_sqs_queue.research_ddb_stream_archiver_dlq[0].arn
      },
      {
        Sid      = "WriteArchiverLogs"
        Effect   = "Allow"
        Action   = ["logs:CreateLogStream", "logs:PutLogEvents"]
        Resource = "${aws_cloudwatch_log_group.research_ddb_stream_archiver[0].arn}:log-stream:*"
      },
    ]
  })
}

resource "aws_lambda_function" "research_ddb_stream_archiver" {
  count = var.enable_research_data_protection ? 1 : 0

  function_name    = local.research_archiver_name
  role             = aws_iam_role.research_ddb_stream_archiver[0].arn
  runtime          = "python3.12"
  handler          = "ddb_stream_archiver.handler"
  filename         = data.archive_file.research_ddb_stream_archiver.output_path
  source_code_hash = data.archive_file.research_ddb_stream_archiver.output_base64sha256
  timeout          = 30
  memory_size      = 128

  environment {
    variables = {
      AUDIT_BUCKET = aws_s3_bucket.storage["audit_logs"].id
    }
  }

  depends_on = [
    aws_iam_role_policy.research_ddb_stream_archiver,
    aws_cloudwatch_log_group.research_ddb_stream_archiver,
  ]
}

resource "aws_lambda_event_source_mapping" "research_ddb_stream_archiver" {
  for_each = local.research_stream_arns

  event_source_arn               = each.value
  function_name                  = aws_lambda_function.research_ddb_stream_archiver[0].arn
  starting_position              = "TRIM_HORIZON"
  batch_size                     = 10
  enabled                        = true
  bisect_batch_on_function_error = true
  maximum_retry_attempts         = 5

  destination_config {
    on_failure {
      destination_arn = aws_sqs_queue.research_ddb_stream_archiver_dlq[0].arn
    }
  }
}

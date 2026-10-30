locals {
  audit_trail_name = "${local.network_name}-audit"
  audit_trail_arn  = "arn:aws:cloudtrail:${var.aws_region}:${data.aws_caller_identity.current.account_id}:trail/${local.audit_trail_name}"
}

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

resource "aws_s3_bucket_lifecycle_configuration" "audit_logs" {
  bucket = aws_s3_bucket.storage["audit_logs"].id
  rule {
    id     = "audit-retention"
    status = "Enabled"
    filter { prefix = "" }
    expiration { days = 90 }
    noncurrent_version_expiration { noncurrent_days = 90 }
    abort_incomplete_multipart_upload { days_after_initiation = 7 }
  }
  rule {
    id     = "remove-expired-delete-markers"
    status = "Enabled"
    filter { prefix = "" }
    expiration { expired_object_delete_marker = true }
  }
  depends_on = [aws_s3_bucket_versioning.storage]
}

resource "aws_cloudtrail" "audit" {
  name                          = local.audit_trail_name
  s3_bucket_name                = aws_s3_bucket.storage["audit_logs"].id
  s3_key_prefix                 = "cloudtrail"
  include_global_service_events = true
  is_multi_region_trail         = true
  enable_logging                = true
  enable_log_file_validation    = true

  advanced_event_selector {
    name = "ManagementEvents"
    field_selector {
      field  = "eventCategory"
      equals = ["Management"]
    }
  }
  advanced_event_selector {
    name = "PhotoObjectEventsOnly"
    field_selector {
      field  = "eventCategory"
      equals = ["Data"]
    }
    field_selector {
      field  = "resources.type"
      equals = ["AWS::S3::Object"]
    }
    field_selector {
      field       = "resources.ARN"
      starts_with = concat(["${aws_s3_bucket.storage["photos"].arn}/"], [for scenario in module.research_scenarios : "${scenario.photo_bucket_arn}/"])
    }
  }

  dynamic "advanced_event_selector" {
    for_each = var.enable_research_data_protection ? [true] : []

    content {
      name = "ResearchDynamoDBDataEvents"

      field_selector {
        field  = "eventCategory"
        equals = ["Data"]
      }

      field_selector {
        field  = "resources.type"
        equals = ["AWS::DynamoDB::Table"]
      }

      field_selector {
        field = "resources.ARN"
        equals = concat([
          aws_dynamodb_table.folders.arn,
          aws_dynamodb_table.photos.arn,
        ], local.scenario_table_arns)
      }

      field_selector {
        field = "eventName"
        equals = [
          "BatchGetItem",
          "BatchWriteItem",
          "DeleteItem",
          "GetItem",
          "PutItem",
          "Query",
          "Scan",
          "TransactGetItems",
          "TransactWriteItems",
          "UpdateItem",
        ]
      }
    }
  }
  depends_on = [aws_s3_bucket_policy.storage]
}

# An administrator can attach this policy to the designated audit reader.
# Neither the app role nor the GitHub deployment role gets audit read/delete access.
resource "aws_iam_policy" "audit_read" {
  name        = "${local.network_name}-audit-read"
  description = "Read project audit records without modifying or deleting them"
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect    = "Allow"
        Action    = ["s3:ListBucket"]
        Resource  = aws_s3_bucket.storage["audit_logs"].arn
        Condition = { StringLike = { "s3:prefix" = ["cloudtrail/*", "dynamodb-streams/*"] } }
      },
      {
        Effect = "Allow"
        Action = ["s3:GetObject", "s3:GetObjectVersion"]
        Resource = [
          "${aws_s3_bucket.storage["audit_logs"].arn}/cloudtrail/*",
          "${aws_s3_bucket.storage["audit_logs"].arn}/dynamodb-streams/*",
        ]
      },
      {
        Effect = "Allow"
        Action = ["logs:DescribeLogStreams", "logs:GetLogEvents", "logs:FilterLogEvents", "logs:StartQuery"]
        Resource = [
          "${aws_cloudwatch_log_group.api_access.arn}:*",
          "${aws_cloudwatch_log_group.backend.arn}:*",
        ]
      },
      {
        Effect   = "Allow"
        Action   = ["logs:GetQueryResults", "logs:StopQuery"]
        Resource = "*"
      },
    ]
  })
}

output "observability" {
  value = {
    api_log_group                   = aws_cloudwatch_log_group.api_access.name
    app_log_group                   = aws_cloudwatch_log_group.backend.name
    trail_name                      = aws_cloudtrail.audit.name
    audit_bucket                    = aws_s3_bucket.storage["audit_logs"].id
    audit_read_policy               = aws_iam_policy.audit_read.arn
    dynamodb_streams_archive_prefix = var.enable_research_data_protection ? "s3://${aws_s3_bucket.storage["audit_logs"].id}/dynamodb-streams/" : null
    dynamodb_stream_archiver        = var.enable_research_data_protection ? aws_lambda_function.research_ddb_stream_archiver[0].function_name : null
    dynamodb_stream_failure_queue   = var.enable_research_data_protection ? aws_sqs_queue.research_ddb_stream_archiver_dlq[0].url : null
  }
}

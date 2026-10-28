data "aws_caller_identity" "current" {}

locals {
  storage_buckets = {
    photos     = "photos"
    audit_logs = "audit-logs"
  }
}

resource "aws_s3_bucket" "storage" {
  for_each = local.storage_buckets

  bucket = (
    var.environment == "research" && each.key == "audit_logs"
    ? "${var.project_name}-${var.environment}-audit-${data.aws_caller_identity.current.account_id}-${var.aws_region}"
    : "${var.project_name}-${var.environment}-${each.value}-${data.aws_caller_identity.current.account_id}-${var.aws_region}"
  )

  force_destroy = false

  tags = {
    Purpose = each.value
  }
}

resource "aws_s3_bucket_public_access_block" "storage" {
  for_each = aws_s3_bucket.storage

  bucket = each.value.id

  block_public_acls       = true
  block_public_policy     = true
  ignore_public_acls      = true
  restrict_public_buckets = true
}

resource "aws_s3_bucket_ownership_controls" "storage" {
  for_each = aws_s3_bucket.storage

  bucket = each.value.id

  rule {
    object_ownership = "BucketOwnerEnforced"
  }
}

resource "aws_s3_bucket_server_side_encryption_configuration" "storage" {
  for_each = aws_s3_bucket.storage

  bucket = each.value.id

  rule {
    apply_server_side_encryption_by_default {
      sse_algorithm = "AES256"
    }

    blocked_encryption_types = (
      var.environment == "research" && each.key == "photos"
      ? (var.enable_sse_c_experiment ? ["NONE"] : ["SSE-C"])
      : null
    )
  }
}

resource "aws_s3_bucket_versioning" "storage" {
  for_each = aws_s3_bucket.storage

  bucket = each.value.id

  versioning_configuration {
    status = "Enabled"
  }
}

resource "aws_s3_bucket_policy" "storage" {
  for_each = aws_s3_bucket.storage

  bucket = each.value.id

  policy = jsonencode({
    Version = "2012-10-17"
    Statement = concat([
      {
        Sid       = "DenyInsecureTransport"
        Effect    = "Deny"
        Principal = "*"
        Action    = "s3:*"
        Resource = [
          each.value.arn,
          "${each.value.arn}/*",
        ]
        Condition = {
          Bool = {
            "aws:SecureTransport"       = "false"
            "aws:PrincipalIsAWSService" = "false"
          }
        }
      },
      ], each.key == "audit_logs" ? [
      {
        Sid       = "CloudTrailBucketAclCheck"
        Effect    = "Allow"
        Principal = { Service = "cloudtrail.amazonaws.com" }
        Action    = "s3:GetBucketAcl"
        Resource  = each.value.arn
        Condition = { StringEquals = { "aws:SourceArn" = local.audit_trail_arn } }
      },
      {
        Sid       = "CloudTrailWrite"
        Effect    = "Allow"
        Principal = { Service = "cloudtrail.amazonaws.com" }
        Action    = "s3:PutObject"
        Resource  = "${each.value.arn}/cloudtrail/AWSLogs/${data.aws_caller_identity.current.account_id}/*"
        Condition = {
          StringEquals = {
            "aws:SourceArn" = local.audit_trail_arn
            "s3:x-amz-acl"  = "bucket-owner-full-control"
          }
        }
      },
    ] : [])
  })

  depends_on = [
    aws_s3_bucket_public_access_block.storage,
  ]
}

resource "aws_s3_bucket_cors_configuration" "photos" {
  bucket = aws_s3_bucket.storage["photos"].id

  cors_rule {
    id = "frontend-photo-access"

    allowed_origins = distinct(concat(var.s3_allowed_origins, [local.frontend_origin]))
    allowed_methods = ["GET", "HEAD", "PUT"]
    allowed_headers = ["*"]
    expose_headers  = ["ETag"]

    max_age_seconds = 300
  }
}

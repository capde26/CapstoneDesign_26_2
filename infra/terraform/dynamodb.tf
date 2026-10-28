resource "aws_dynamodb_table" "folders" {
  name         = "${var.project_name}-${var.environment}-folders"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "folderId"

  attribute {
    name = "folderId"
    type = "S"
  }

  deletion_protection_enabled = true

  dynamic "point_in_time_recovery" {
    for_each = var.enable_research_data_protection ? [true] : []
    content {
      enabled = true
    }
  }

  stream_enabled   = var.enable_research_data_protection ? true : null
  stream_view_type = var.enable_research_data_protection ? "NEW_AND_OLD_IMAGES" : null

  tags = {
    Name = "${var.project_name}-${var.environment}-folders"
  }
}

resource "aws_dynamodb_table" "photos" {
  name         = "${var.project_name}-${var.environment}-photos"
  billing_mode = "PAY_PER_REQUEST"
  hash_key     = "photoId"

  attribute {
    name = "photoId"
    type = "S"
  }

  attribute {
    name = "folderId"
    type = "S"
  }

  attribute {
    name = "createdAtPhotoId"
    type = "S"
  }

  global_secondary_index {
    name            = "byFolderCreatedAt"
    projection_type = "KEYS_ONLY"

    key_schema {
      attribute_name = "folderId"
      key_type       = "HASH"
    }

    key_schema {
      attribute_name = "createdAtPhotoId"
      key_type       = "RANGE"
    }
  }

  deletion_protection_enabled = true

  dynamic "point_in_time_recovery" {
    for_each = var.enable_research_data_protection ? [true] : []
    content {
      enabled = true
    }
  }

  stream_enabled   = var.enable_research_data_protection ? true : null
  stream_view_type = var.enable_research_data_protection ? "NEW_AND_OLD_IMAGES" : null

  tags = {
    Name = "${var.project_name}-${var.environment}-photos"
  }
}

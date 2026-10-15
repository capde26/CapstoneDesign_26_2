data "aws_iam_policy_document" "backend_assume_role" {
  statement {
    sid     = "AllowEC2AssumeRole"
    effect  = "Allow"
    actions = ["sts:AssumeRole"]

    principals {
      type        = "Service"
      identifiers = ["ec2.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "backend" {
  name = "${var.project_name}-${var.environment}-backend"

  assume_role_policy = data.aws_iam_policy_document.backend_assume_role.json

  tags = {
    Name = "${var.project_name}-${var.environment}-backend"
  }
}

resource "aws_iam_role_policy_attachment" "backend_ssm" {
  role       = aws_iam_role.backend.name
  policy_arn = "arn:aws:iam::aws:policy/AmazonSSMManagedInstanceCore"
}

resource "aws_iam_instance_profile" "backend" {
  name = "${var.project_name}-${var.environment}-backend"
  role = aws_iam_role.backend.name
}

data "aws_iam_policy_document" "backend_storage" {
  statement {
    sid    = "ReadWritePhotoObjects"
    effect = "Allow"

    actions = [
      "s3:GetObject",
      "s3:PutObject",
      "s3:DeleteObject",
    ]

    resources = [
      "${aws_s3_bucket.storage["photos"].arn}/*",
    ]
  }

  statement {
    sid    = "AccessFolders"
    effect = "Allow"

    actions = [
      "dynamodb:GetItem",
      "dynamodb:PutItem",
      "dynamodb:Scan",
    ]

    resources = [
      aws_dynamodb_table.folders.arn,
    ]
  }

  statement {
    sid    = "AccessPhotoMetadata"
    effect = "Allow"

    actions = [
      "dynamodb:GetItem",
      "dynamodb:BatchGetItem",
      "dynamodb:PutItem",
      "dynamodb:UpdateItem",
      "dynamodb:DeleteItem",
    ]

    resources = [
      aws_dynamodb_table.photos.arn,
    ]
  }

  statement {
    sid    = "QueryPhotosByFolder"
    effect = "Allow"

    actions = [
      "dynamodb:Query",
    ]

    resources = [
      "${aws_dynamodb_table.photos.arn}/index/byFolderCreatedAt",
    ]
  }
}

resource "aws_iam_role_policy" "backend_storage" {
  name   = "${var.project_name}-${var.environment}-backend-storage"
  role   = aws_iam_role.backend.id
  policy = data.aws_iam_policy_document.backend_storage.json
}

data "aws_iam_policy_document" "backend_ecr" {
  statement {
    sid       = "AuthenticateToECR"
    effect    = "Allow"
    actions   = ["ecr:GetAuthorizationToken"]
    resources = ["*"]
  }

  statement {
    sid    = "PullBackendImage"
    effect = "Allow"

    actions = [
      "ecr:BatchCheckLayerAvailability",
      "ecr:GetDownloadUrlForLayer",
      "ecr:BatchGetImage",
    ]

    resources = [
      aws_ecr_repository.backend.arn,
    ]
  }
}

resource "aws_iam_role_policy" "backend_ecr" {
  name   = "${var.project_name}-${var.environment}-backend-ecr"
  role   = aws_iam_role.backend.id
  policy = data.aws_iam_policy_document.backend_ecr.json
}

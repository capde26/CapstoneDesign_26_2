resource "aws_launch_template" "backend" {
  name_prefix   = "${var.project_name}-${var.environment}-backend-"
  image_id      = var.backend_ami_id
  instance_type = "t3.small"

  iam_instance_profile {
    name = aws_iam_instance_profile.backend.name
  }

  network_interfaces {
    device_index                = 0
    subnet_id                   = var.private_subnet_id
    associate_public_ip_address = false
    delete_on_termination       = true

    security_groups = [
      aws_security_group.backend.id,
    ]
  }

  metadata_options {
    http_endpoint               = "enabled"
    http_tokens                 = "required"
    http_put_response_hop_limit = 2
    instance_metadata_tags      = "disabled"
  }

  credit_specification {
    cpu_credits = "standard"
  }

  block_device_mappings {
    device_name = "/dev/xvda"

    ebs {
      volume_type           = "gp3"
      volume_size           = 20
      encrypted             = true
      delete_on_termination = true
    }
  }

  user_data = base64encode(templatefile("${path.module}/backend-user-data.sh.tftpl", {
    region  = var.aws_region
    image   = var.backend_image
    bucket  = aws_s3_bucket.photos.id
    folders = aws_dynamodb_table.folders.name
    photos  = aws_dynamodb_table.photos.name
    issuer  = "https://${aws_cognito_user_pool.main.endpoint}"
    client  = aws_cognito_user_pool_client.web.id
    origin  = local.frontend_origin
    logs    = aws_cloudwatch_log_group.backend.name
  }))

  tag_specifications {
    resource_type = "volume"

    tags = {
      Name        = "${var.project_name}-${var.environment}-backend-root"
      Project     = var.project_name
      Environment = var.environment
      ManagedBy   = "Terraform"
    }
  }
}

resource "aws_instance" "backend" {
  # Keep the value explicit: the provider otherwise plans to clear inherited
  # launch-template user data on the next apply, which stops/restarts the host.
  user_data = base64decode(aws_launch_template.backend.user_data)

  launch_template {
    id      = aws_launch_template.backend.id
    version = tostring(aws_launch_template.backend.latest_version)
  }

  tags = {
    Name = "${var.project_name}-${var.environment}-backend"
  }

  depends_on = [
    aws_iam_role_policy_attachment.backend_ssm,
    aws_iam_role_policy.backend_storage,
    aws_iam_role_policy.backend_ecr,
    aws_iam_role_policy.backend_logs,
    aws_vpc_security_group_egress_rule.backend_https,
  ]
}

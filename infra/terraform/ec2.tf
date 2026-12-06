resource "aws_launch_template" "backend" {
  name_prefix   = "${var.project_name}-${var.environment}-backend-"
  image_id      = var.backend_ami_id
  instance_type = "t3.small"

  iam_instance_profile {
    name = aws_iam_instance_profile.backend.name
  }

  network_interfaces {
    device_index                = 0
    subnet_id                   = aws_subnet.private["a"].id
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

  user_data = filebase64(
    "${path.module}/templates/backend-user-data.sh"
  )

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
    aws_route.private_internet,
    aws_route_table_association.private,
    aws_vpc_security_group_egress_rule.backend_https,
  ]
}

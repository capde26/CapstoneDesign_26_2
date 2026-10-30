resource "aws_security_group" "backend" {
  name        = "${local.network_name}-backend-sg"
  description = "Security group for backend EC2"
  vpc_id      = var.vpc_id

  tags = {
    Name = "${local.network_name}-backend-sg"
  }
}

# --------------------------------------------------
# VPC Link -> ALB
# --------------------------------------------------

resource "aws_vpc_security_group_egress_rule" "vpc_link_to_alb" {
  security_group_id            = var.shared_vpc_link_security_group_id
  referenced_security_group_id = var.shared_alb_security_group_id

  ip_protocol = "tcp"
  from_port   = var.alb_listener_port
  to_port     = var.alb_listener_port

  description = "Allow VPC Link to internal ALB"
}

resource "aws_vpc_security_group_ingress_rule" "alb_from_vpc_link" {
  security_group_id            = var.shared_alb_security_group_id
  referenced_security_group_id = var.shared_vpc_link_security_group_id

  ip_protocol = "tcp"
  from_port   = var.alb_listener_port
  to_port     = var.alb_listener_port

  description = "Allow ALB requests from VPC Link"
}

# --------------------------------------------------
# ALB -> EC2
# 앱 요청과 동일 포트의 헬스 체크에 사용한다.
# --------------------------------------------------

resource "aws_vpc_security_group_egress_rule" "alb_to_backend" {
  security_group_id            = var.shared_alb_security_group_id
  referenced_security_group_id = aws_security_group.backend.id

  ip_protocol = "tcp"
  from_port   = var.backend_port
  to_port     = var.backend_port

  description = "Allow ALB requests and health checks to backend"
}

resource "aws_vpc_security_group_ingress_rule" "backend_from_alb" {
  security_group_id            = aws_security_group.backend.id
  referenced_security_group_id = var.shared_alb_security_group_id

  ip_protocol = "tcp"
  from_port   = var.backend_port
  to_port     = var.backend_port

  description = "Allow backend requests from ALB"
}

# --------------------------------------------------
# EC2 -> 외부 TCP 443
# 일반 외부 목적지는 NAT, S3/DynamoDB는 엔드포인트 경로 사용
# --------------------------------------------------

resource "aws_vpc_security_group_egress_rule" "backend_https" {
  security_group_id = aws_security_group.backend.id

  cidr_ipv4   = "0.0.0.0/0"
  ip_protocol = "tcp"
  from_port   = 443
  to_port     = 443

  description = "Allow outbound TCP 443 for AWS APIs and image downloads"
}
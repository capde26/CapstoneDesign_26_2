# 사설 서브넷에 내부 ALB 생성
resource "aws_lb" "backend" {
  name               = "${local.network_name}-alb"
  internal           = true
  load_balancer_type = "application"

  security_groups = [
    aws_security_group.alb.id,
  ]

  subnets = [
    aws_subnet.private["a"].id,
    aws_subnet.private["c"].id,
  ]

  tags = {
    Name = "${local.network_name}-alb"
  }
}

# 백엔드 요청을 전달할 대상 그룹
resource "aws_lb_target_group" "backend" {
  name        = "${local.network_name}-tg"
  port        = var.backend_port
  protocol    = "HTTP"
  target_type = "instance"
  vpc_id      = aws_vpc.main.id

  health_check {
    enabled             = true
    protocol            = "HTTP"
    path                = "/health"
    port                = "traffic-port"
    matcher             = "200"
    interval            = 30
    timeout             = 5
    healthy_threshold   = 2
    unhealthy_threshold = 3
  }

  tags = {
    Name = "${local.network_name}-tg"
  }
}

# 기존 EC2를 대상 그룹에 등록
resource "aws_lb_target_group_attachment" "backend" {
  target_group_arn = aws_lb_target_group.backend.arn
  target_id        = aws_instance.backend.id
  port             = var.backend_port
}

# ALB의 HTTP 요청을 백엔드 대상 그룹으로 전달
resource "aws_lb_listener" "backend" {
  load_balancer_arn = aws_lb.backend.arn
  port              = var.alb_listener_port
  protocol          = "HTTP"

  default_action {
    type             = "forward"
    target_group_arn = aws_lb_target_group.backend.arn
  }
}
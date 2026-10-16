# API Gateway에서 사설 ALB로 연결할 VPC Link
resource "aws_apigatewayv2_vpc_link" "backend" {
  name = "${local.network_name}-vpc-link"

  security_group_ids = [
    aws_security_group.vpc_link.id,
  ]

  subnet_ids = [
    aws_subnet.private["a"].id,
    aws_subnet.private["c"].id,
  ]

  tags = {
    Name = "${local.network_name}-vpc-link"
  }
}

# 외부 요청을 받을 HTTP API
resource "aws_apigatewayv2_api" "backend" {
  name          = "${local.network_name}-api"
  protocol_type = "HTTP"

  cors_configuration {
    allow_origins = distinct(concat(var.api_allowed_origins, [local.frontend_origin]))

    allow_methods = [
      "GET",
      "POST",
      "PUT",
      "PATCH",
      "DELETE",
      "OPTIONS",
    ]

    allow_headers = [
      "authorization",
      "content-type",
    ]

    allow_credentials = false
    max_age           = 300
  }
}

# VPC Link를 통해 ALB 리스너에 요청 전달
resource "aws_apigatewayv2_integration" "backend" {
  api_id = aws_apigatewayv2_api.backend.id

  integration_type   = "HTTP_PROXY"
  integration_method = "ANY"
  integration_uri    = aws_lb_listener.backend.arn

  connection_type = "VPC_LINK"
  connection_id   = aws_apigatewayv2_vpc_link.backend.id

  payload_format_version = "1.0"
  timeout_milliseconds   = 30000

  request_parameters = {
    "overwrite:path" = "$request.path"
  }
}

# 상태 확인 API 라우트
resource "aws_apigatewayv2_route" "health" {
  api_id = aws_apigatewayv2_api.backend.id

  route_key          = "GET /health"
  authorization_type = "NONE"
  target             = "integrations/${aws_apigatewayv2_integration.backend.id}"
}

# 기본 스테이지에 자동 배포
resource "aws_apigatewayv2_stage" "default" {
  api_id = aws_apigatewayv2_api.backend.id

  name        = "$default"
  auto_deploy = true

  # Allowlist only: no path/query/body/headers, tokens or integration error text.
  access_log_settings {
    destination_arn = aws_cloudwatch_log_group.api_access.arn
    format = jsonencode({
      requestId      = "$context.requestId"
      requestTime    = "$context.requestTime"
      httpMethod     = "$context.httpMethod"
      routeKey       = "$context.routeKey"
      status         = "$context.status"
      responseLength = "$context.responseLength"
    })
  }

  depends_on = [
    aws_apigatewayv2_route.health,
  ]
}

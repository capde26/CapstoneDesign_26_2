# 기존 Cognito 사용자 풀과 웹 클라이언트를 사용하는 JWT Authorizer
resource "aws_apigatewayv2_authorizer" "cognito" {
  api_id = aws_apigatewayv2_api.backend.id

  name            = "${local.network_name}-cognito-jwt"
  authorizer_type = "JWT"

  identity_sources = [
    "$request.header.Authorization",
  ]

  jwt_configuration {
    issuer = "https://${aws_cognito_user_pool.main.endpoint}"

    audience = [
      aws_cognito_user_pool_client.web.id,
    ]
  }
}

# 명시적으로 등록한 경로 외의 백엔드 요청에는 JWT 인증 적용
resource "aws_apigatewayv2_route" "protected_proxy" {
  api_id = aws_apigatewayv2_api.backend.id

  route_key          = "ANY /{proxy+}"
  authorization_type = "JWT"
  authorizer_id      = aws_apigatewayv2_authorizer.cognito.id

  authorization_scopes = [
    "aws.cognito.signin.user.admin",
  ]

  target = "integrations/${aws_apigatewayv2_integration.backend.id}"
}

# 인증 검증용 요청을 기존 백엔드 /health로 전달
resource "aws_apigatewayv2_integration" "authenticated_health" {
  api_id = aws_apigatewayv2_api.backend.id

  integration_type   = "HTTP_PROXY"
  integration_method = "GET"
  integration_uri    = aws_lb_listener.backend.arn

  connection_type = "VPC_LINK"
  connection_id   = aws_apigatewayv2_vpc_link.backend.id

  payload_format_version = "1.0"
  timeout_milliseconds   = 30000

  request_parameters = {
    "overwrite:path" = "/health"
  }
}

resource "aws_apigatewayv2_route" "authenticated_health" {
  api_id = aws_apigatewayv2_api.backend.id

  route_key          = "GET /auth/health"
  authorization_type = "JWT"
  authorizer_id      = aws_apigatewayv2_authorizer.cognito.id

  authorization_scopes = [
    "aws.cognito.signin.user.admin",
  ]

  target = "integrations/${aws_apigatewayv2_integration.authenticated_health.id}"
}

# 브라우저 CORS 사전 요청은 JWT 없이 허용
resource "aws_apigatewayv2_route" "options_preflight" {
  api_id = aws_apigatewayv2_api.backend.id

  route_key          = "OPTIONS /{proxy+}"
  authorization_type = "NONE"
  target             = "integrations/${aws_apigatewayv2_integration.authenticated_health.id}"
}

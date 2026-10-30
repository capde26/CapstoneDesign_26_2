output "stream_arns" {
  value = { folders = aws_dynamodb_table.folders.stream_arn, photos = aws_dynamodb_table.photos.stream_arn }
}
output "table_arns" {
  value = [aws_dynamodb_table.folders.arn, aws_dynamodb_table.photos.arn]
}
output "photo_bucket_arn" { value = aws_s3_bucket.photos.arn }
output "api_id" { value = aws_apigatewayv2_api.backend.id }
output "connection" {
  value = {
    environment              = var.environment
    instance_id              = aws_instance.backend.id
    role_arn                 = aws_iam_role.backend.arn
    frontend_url             = local.frontend_origin
    frontend_bucket          = aws_s3_bucket.frontend.id
    frontend_distribution_id = aws_cloudfront_distribution.frontend.id
    frontend_deploy_role_arn = aws_iam_role.github_frontend_deploy.arn
    api_url                  = aws_apigatewayv2_api.backend.api_endpoint
    user_pool_id             = aws_cognito_user_pool.main.id
    client_id                = aws_cognito_user_pool_client.web.id
    photos_bucket            = aws_s3_bucket.photos.id
    folders_table            = aws_dynamodb_table.folders.name
    photos_table             = aws_dynamodb_table.photos.name
    backend_log_group        = aws_cloudwatch_log_group.backend.name
    api_log_group            = aws_cloudwatch_log_group.api_access.name
    listener_port            = var.alb_listener_port
    backend_image            = var.backend_image
  }
}

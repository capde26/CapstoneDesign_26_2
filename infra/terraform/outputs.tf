output "vpc_id" {
  description = "프로젝트 VPC ID"
  value       = aws_vpc.main
}

output "public_subnet_ids" {
  description = "가용 영역 구분별 퍼블릭 서브넷 ID"

  value = {
    for key, subnet in aws_subnet.public :
    key => subnet.id
  }
}

output "private_subnet_ids" {
  description = "가용 영역 구분별 프라이빗 서브넷 ID"

  value = {
    for key, subnet in aws_subnet.private :
    key => subnet.id
  }
}

output "internet_gateway_id" {
  description = "Internet Gateway ID"
  value       = aws_internet_gateway.main.id
}

output "nat_gateway_id" {
  description = "공유 NAT Gatewawy ID"
  value       = aws_nat_gateway.main.id
}

output "nat_public_ip" {
  description = "NAT Gateway의 외부 통신 IPv4 주소"
  value       = aws_eip.nat.public_ip
}

output "public_route_table_id" {
  description = "퍼블릭 서브넷 공용 라우팅 테이블 ID"
  value       = aws_route_table.public.id
}

output "private_route_table_ids" {
  description = "가용 영역별 프라이빗 라우팅 테이블 ID"

  value = {
    for key, route_table in aws_route_table.private :
    key => route_table.id
  }
}

output "s3_endpoint_id" {
  description = "S3 Gateway Endpoint ID"
  value       = aws_vpc_endpoint.s3.id
}

output "dynamodb_endpoint_id" {
  description = "DynamoDB Gateway Endpoint ID"
  value       = aws_vpc_endpoint.dynamodb.id
}

output "s3_prefix_list_id" {
  description = "S3 서비스 주소 범위를 나타내는 Prefix List ID"
  value       = aws_vpc_endpoint.s3.prefix_list_id
}

output "dynamodb_prefix_list_id" {
  description = "DynamoDB 서비스 주소 범위를 나타내는 Prefix List ID"
  value       = aws_vpc_endpoint.dynamodb.prefix_list_id
}

output "vpc_link_security_group_id" {
  description = "VPC Link에 연결할 보안 그룹 ID"
  value       = aws_security_group.vpc_link.id
}

output "alb_security_group_id" {
  description = "Internal ALB에 연결할 보안 그룹 ID"
  value       = aws_security_group.alb.id
}

output "backend_security_group_id" {
  description = "백엔드 EC2에 연결할 보안 그룹 ID"
  value       = aws_security_group.backend.id
}

output "cognito_user_pool_id" {
  description = "Cognito 사용자 풀 ID"
  value       = aws_cognito_user_pool.main.id
}

output "cognito_client_id" {
  description = "웹 앱 클라이언트 ID"
  value       = aws_cognito_user_pool_client.web.id
}

output "cognito_issuer" {
  description = "JWT 발급자 주소"
  value       = "https://${aws_cognito_user_pool.main.endpoint}"
}

output "aws_region" {
  description = "애플리케이션에서 사용할 AWS 리전"
  value       = var.aws_region
}

output "dynamodb_folders_table_name" {
  description = "폴더 메타데이터 테이블 이름"
  value       = aws_dynamodb_table.folders.name
}

output "dynamodb_photos_table_name" {
  description = "사진 메타데이터 테이블 이름"
  value       = aws_dynamodb_table.photos.name
}

output "dynamodb_folders_table_arn" {
  description = "백엔드 IAM 정책에 사용할 폴더 테이블 ARN"
  value       = aws_dynamodb_table.folders.arn
}

output "dynamodb_photos_table_arn" {
  description = "백엔드 IAM 정책에 사용할 사진 테이블 ARN"
  value       = aws_dynamodb_table.photos.arn
}

output "dynamodb_photos_folder_index_arn" {
  description = "백엔드 IAM 정책에 사용할 폴더별 사진 인덱스 ARN"
  value       = "${aws_dynamodb_table.photos.arn}/index/byFolderCreatedAt"
}

output "s3_bucket_name" {
  description = "백엔드 S3_BUCKET_NAME에 사용할 사진 버킷 이름"
  value       = aws_s3_bucket.storage["photos"].id
}

output "s3_photos_bucket_arn" {
  description = "사진 버킷 ARN"
  value       = aws_s3_bucket.storage["photos"].arn
}

output "s3_audit_logs_bucket_name" {
  description = "감사 로그 버킷 이름"
  value       = aws_s3_bucket.storage["audit_logs"].id
}

output "s3_audit_logs_bucket_arn" {
  description = "감사 로그 버킷 ARN"
  value       = aws_s3_bucket.storage["audit_logs"].arn
}

output "backend_iam_role_arn" {
  description = "백엔드 EC2의 IAM 역할 ARN"
  value       = aws_iam_role.backend.arn
}

output "backend_instance_profile_name" {
  description = "백엔드 EC2에 연결할 인스턴스 프로파일 이름"
  value       = aws_iam_instance_profile.backend.name
}

output "backend_instance_id" {
  description = "백엔드 EC2 인스턴스 ID"
  value       = aws_instance.backend.id
}

output "backend_private_ip" {
  description = "백엔드 EC2 사설 IP"
  value       = aws_instance.backend.private_ip
}

output "backend_ecr_repository_url" {
  description = "백엔드 Docker 이미지 저장소 주소"
  value       = aws_ecr_repository.backend.repository_url
}

output "backend_api_endpoint" {
  description = "백엔드 HTTP API 기본 주소"
  value       = aws_apigatewayv2_api.backend.api_endpoint
}

output "backend_vpc_link_id" {
  description = "백엔드 연결용 VPC Link ID"
  value       = aws_apigatewayv2_vpc_link.backend.id
}
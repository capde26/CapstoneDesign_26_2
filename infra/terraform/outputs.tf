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
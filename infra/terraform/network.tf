locals {
  network_name = "${var.project_name}-${var.environment}"
}

resource "aws_vpc" "main" {
  cidr_block = var.vpc_cidr

  enable_dns_support   = true
  enable_dns_hostnames = true

  tags = {
    Name = "${local.network_name}-vpc"
  }
}

resource "aws_subnet" "public" {
  for_each = var.network_subnets

  vpc_id            = aws_vpc.main.id
  cidr_block        = each.value.public_cidr
  availability_zone = each.value.availability_zone

  map_public_ip_on_launch = false

  tags = {
    Name = "${local.network_name}-public-${each.key}"
    Tier = "public"
  }

}

resource "aws_subnet" "private" {
  for_each = var.network_subnets

  vpc_id            = aws_vpc.main.id
  cidr_block        = each.value.private_cidr
  availability_zone = each.value.availability_zone

  map_public_ip_on_launch = false

  tags = {
    Name = "${local.network_name}-private-${each.key}"
    Tier = "private"
  }
}

# VPC와 인터넷을 연결하는 게이트웨이
resource "aws_internet_gateway" "main" {
  vpc_id = aws_vpc.main.id

  tags = {
    Name = "${local.network_name}-igw"
  }
}

# 퍼블릭 서브넷에서 사용할 라우팅 테이블
resource "aws_route_table" "public" {
  vpc_id = aws_vpc.main.id

  tags = {
    Name = "${local.network_name}-public-rt"
  }
}

# 퍼블릭 서브넷의 인터넷 기본 경로
resource "aws_route" "public_internet" {
  route_table_id         = aws_route_table.public.id
  destination_cidr_block = "0.0.0.0/0"
  gateway_id             = aws_internet_gateway.main.id
}

# Public A와 Public C를 퍼블릭 라우팅 테이블에 연결
resource "aws_route_table_association" "public" {
  for_each = aws_subnet.public

  subnet_id      = each.value.id
  route_table_id = aws_route_table.public.id
}

# NAT Gateway에 연결할 고정 공인 IPv4 주소
resource "aws_eip" "nat" {
  domain = "vpc"

  tags = {
    Name = "${local.network_name}-nat-eip"
  }
}

# Public A에 NAT Gateway 1개 생성
resource "aws_nat_gateway" "main" {
  allocation_id     = aws_eip.nat.id
  subnet_id         = aws_subnet.public["a"].id
  connectivity_type = "public"

  depends_on = [
    aws_internet_gateway.main,
    aws_route.public_internet,
    aws_route_table_association.public
  ]

  tags = {
    Name = "${local.network_name}-nat"
  }
}

# 가용 영역별 프라이빗 라우팅 테이블
resource "aws_route_table" "private" {
  for_each = var.network_subnets

  vpc_id = aws_vpc.main.id

  tags = {
    Name = "${local.network_name}-private-${each.key}-rt"
  }
}

# 두 프라이빗 서브넷 모두 동일한 NAT Gateway 사용
resource "aws_route" "private_internet" {
  for_each = var.network_subnets

  route_table_id         = aws_route_table.private[each.key].id
  destination_cidr_block = "0.0.0.0/0"
  nat_gateway_id         = aws_nat_gateway.main.id
}

# 각 프라이빗 서브넷을 해당 라우팅 테이블에 연결
resource "aws_route_table_association" "private" {
  for_each = aws_subnet.private

  subnet_id      = each.value.id
  route_table_id = aws_route_table.private[each.key].id
}
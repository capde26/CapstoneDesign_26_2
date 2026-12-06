variable "project_name" {
  description = "프로젝트 리소스 이름과 태그에 사용할 값"
  type        = string
  default     = "capstone-gallery"
}

variable "environment" {
  description = "배포 환경"
  type        = string
  default     = "dev"
}

variable "reuse_github_oidc_provider" {
  description = "계정에 이미 등록된 GitHub Actions OIDC Provider를 재사용할지 여부"
  type        = bool
  default     = false
}

variable "enable_research_data_protection" {
  description = "research 환경에만 DynamoDB PITR, Streams, 데이터 이벤트 감사를 활성화"
  type        = bool
  default     = false

  validation {
    condition     = !var.enable_research_data_protection || var.environment == "research"
    error_message = "연구 데이터 보호 설정은 environment=research에서만 활성화할 수 있습니다."
  }
}

variable "enable_sse_c_experiment" {
  description = "research 사진 버킷에서 통제된 SSE-C 실험을 허용"
  type        = bool
  default     = false

  validation {
    condition     = !var.enable_sse_c_experiment || (var.environment == "research" && var.enable_research_data_protection)
    error_message = "SSE-C 실험은 연구 데이터 보호가 활성화된 research 환경에서만 허용됩니다."
  }
}

variable "aws_region" {
  description = "AWS 리전"
  type        = string
  default     = "ap-northeast-2"
}

variable "vpc_cidr" {
  description = "프로젝트 VPC의 IPv4 주소 범위"
  type        = string
  default     = "10.20.0.0/16"
}

variable "network_subnets" {
  description = "가용 영역별 퍼블릭 및 프라이빗 서브넷"

  type = map(object({
    availability_zone = string
    public_cidr       = string
    private_cidr      = string
  }))

  default = {
    "a" = {
      availability_zone = "ap-northeast-2a"
      public_cidr       = "10.20.1.0/24"
      private_cidr      = "10.20.11.0/24"
    }

    c = {
      availability_zone = "ap-northeast-2c"
      public_cidr       = "10.20.2.0/24"
      private_cidr      = "10.20.12.0/24"
    }
  }
}

variable "alb_listener_port" {
  description = "VPC Link에서 접근할 Internal ALB 리스너 포트"
  type        = number
  default     = 80

  validation {
    condition = (
      var.alb_listener_port >= 1 &&
      var.alb_listener_port <= 65535 &&
      floor(var.alb_listener_port) == var.alb_listener_port
    )
    error_message = "포트는 1~65535 범위의 정수여야 합니다."
  }
}

variable "backend_port" {
  description = "ALB에서 접근할 EC2 백엔드 애플리케이션 포트"
  type        = number
  default     = 8080

  validation {
    condition = (
      var.backend_port >= 1 &&
      var.backend_port <= 65535 &&
      floor(var.backend_port) == var.backend_port
    )
    error_message = "포트는 1~65535 범위의 정수여야 합니다."
  }
}

variable "s3_allowed_origins" {
  description = "사진 버킷에 브라우저 요청을 보낼 프론트 Origin"
  type        = list(string)
  default     = ["http://localhost:5500"]
}

variable "backend_ami_id" {
  description = "백엔드 EC2용 Amazon Linux 2023 x86_64 AMI ID"
  type        = string

  validation {
    condition     = can(regex("^ami-[0-9a-f]+$", var.backend_ami_id))
    error_message = "유효한 AMI ID를 입력해야 합니다."
  }
}

variable "api_allowed_origins" {
  description = "HTTP API의 브라우저 요청을 허용할 Origin"
  type        = list(string)

  default = [
    "http://localhost:5500",
    "http://127.0.0.1:5500",
  ]
}

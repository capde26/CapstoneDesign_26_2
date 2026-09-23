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

variable "aws_region" {
  description = "AWS 리전"
  type        = string
  default     = "ap-northeast-2"
}
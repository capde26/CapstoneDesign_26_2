variable "project_name" {
  type = string
}
variable "environment" {
  type = string
}
variable "account_id" {
  type = string
}
variable "aws_region" {
  type = string
}
variable "vpc_id" {
  type = string
}
variable "private_subnet_id" {
  type = string
}
variable "shared_alb_arn" {
  type = string
}
variable "shared_alb_security_group_id" {
  type = string
}
variable "shared_vpc_link_id" {
  type = string
}
variable "shared_vpc_link_security_group_id" {
  type = string
}
variable "backend_ami_id" {
  type = string
}
variable "backend_image" {
  type = string
}
variable "ecr_repository_arn" {
  type = string
}
variable "github_assume_role_policy" {
  type = string
}
variable "alb_listener_port" {
  type = number
}
variable "backend_port" {
  type    = number
  default = 8080
}
variable "api_allowed_origins" {
  type    = list(string)
  default = ["http://localhost:5500", "http://127.0.0.1:5500"]
}
variable "allow_sse_c" {
  type    = bool
  default = false
}
locals {
  network_name = "${var.project_name}-${var.environment}"
}

variable "team_user" {
  type = string
}

variable "enable_research_scenarios" {
  description = "Create three independent experiment workloads on the research network"
  type        = bool
  default     = false
  validation {
    condition     = !var.enable_research_scenarios || (var.environment == "research" && var.enable_research_data_protection)
    error_message = "Scenario workloads require the protected research environment."
  }
}
variable "scenario_backend_image" {
  description = "Previously verified research ECR image, pinned by immutable tag or digest"
  type        = string
  default     = ""
  validation {
    condition     = !var.enable_research_scenarios || can(regex("^967307910041[.]dkr[.]ecr[.]ap-northeast-2[.]amazonaws[.]com/capstone-gallery-research-backend[:@].+$", var.scenario_backend_image))
    error_message = "Use a verified image from the research backend repository."
  }
}
variable "scenario_b_allow_sse_c" {
  description = "Allow SSE-C only for scenario B after restoring its baseline and recording keys"
  type        = bool
  default     = false
}
module "research_scenarios" {
  providers                         = { aws = aws, aws.stage = aws.stage }
  depends_on                        = [aws_iam_group_policy.scenario_provisioner, aws_iam_user_group_membership.scenario_deployer]
  source                            = "./modules/research-scenario"
  for_each                          = var.enable_research_scenarios ? { a = 8081, b = 8082, c = 8083 } : {}
  project_name                      = var.project_name
  environment                       = "research-${each.key}"
  account_id                        = data.aws_caller_identity.current.account_id
  aws_region                        = var.aws_region
  vpc_id                            = aws_vpc.main.id
  private_subnet_id                 = aws_subnet.private["a"].id
  shared_alb_arn                    = aws_lb.backend.arn
  shared_alb_security_group_id      = aws_security_group.alb.id
  shared_vpc_link_id                = aws_apigatewayv2_vpc_link.backend.id
  shared_vpc_link_security_group_id = aws_security_group.vpc_link.id
  alb_listener_port                 = each.value
  backend_ami_id                    = var.backend_ami_id
  backend_image                     = var.scenario_backend_image
  ecr_repository_arn                = aws_ecr_repository.backend.arn
  github_assume_role_policy         = data.aws_iam_policy_document.github_actions_assume_role.json
  team_user                         = { a = "soome", b = "siyeon", c = "tthungjun" }[each.key]
  allow_sse_c                       = each.key == "b" && var.scenario_b_allow_sse_c
}
locals {
  scenario_table_arns = flatten([for scenario in module.research_scenarios : scenario.table_arns])
  scenario_stream_arns = merge({}, [for key, scenario in module.research_scenarios : {
    for table, arn in scenario.stream_arns : "${key}_${table}" => arn
  }]...)
}
output "research_scenarios" {
  value = { for key, scenario in module.research_scenarios : key => scenario.connection }
}

resource "aws_iam_group" "scenario_deployer" {
  count = var.enable_research_scenarios ? 1 : 0
  name  = "${local.network_name}-scenario-deployer"
}
resource "aws_iam_user_group_membership" "scenario_deployer" {
  count  = var.enable_research_scenarios ? 1 : 0
  user   = "tthungjun"
  groups = [aws_iam_group.scenario_deployer[0].name]
}
resource "aws_iam_group_policy" "scenario_deployer" {
  count = var.enable_research_scenarios ? 1 : 0
  name  = "publish-scenario-frontends-and-manage-backends"
  group = aws_iam_group.scenario_deployer[0].name
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      { Effect = "Allow", Action = ["s3:ListBucket"], Resource = [for scenario in module.research_scenarios : "arn:aws:s3:::${scenario.connection.frontend_bucket}"] },
      { Effect = "Allow", Action = ["s3:PutObject", "s3:GetObject"], Resource = [for scenario in module.research_scenarios : "arn:aws:s3:::${scenario.connection.frontend_bucket}/*"] },
      { Effect = "Allow", Action = ["cloudfront:CreateInvalidation", "cloudfront:GetInvalidation"], Resource = [for scenario in module.research_scenarios : "arn:aws:cloudfront::${data.aws_caller_identity.current.account_id}:distribution/${scenario.connection.frontend_distribution_id}"] },
      { Effect = "Allow", Action = ["ssm:SendCommand"], Resource = concat([for scenario in module.research_scenarios : "arn:aws:ec2:${var.aws_region}:${data.aws_caller_identity.current.account_id}:instance/${scenario.connection.instance_id}"], ["arn:aws:ssm:${var.aws_region}::document/AWS-RunShellScript"]) },
      { Effect = "Allow", Action = ["ssm:GetCommandInvocation"], Resource = "*" }
    ]
  })
}

# Bootstrap permissions use known prefixes, so they can be applied before EC2.
resource "aws_iam_group_policy" "scenario_provisioner" {
  count = var.enable_research_scenarios ? 1 : 0
  name  = "manage-scenario-log-groups"
  group = aws_iam_group.scenario_deployer[0].name
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [
      {
        Effect   = "Allow"
        Action   = ["logs:CreateLogGroup", "logs:DeleteLogGroup", "logs:PutRetentionPolicy", "logs:DeleteRetentionPolicy", "logs:DescribeLogStreams", "logs:GetLogEvents", "logs:FilterLogEvents", "logs:ListTagsForResource", "logs:TagResource", "logs:UntagResource", "logs:TagLogGroup", "logs:UntagLogGroup"]
        Resource = [for key in ["a", "b", "c"] : "arn:aws:logs:${var.aws_region}:${data.aws_caller_identity.current.account_id}:log-group:/capstone/research-${key}/*"]
      },
      { Effect = "Allow", Action = ["logs:DescribeLogGroups"], Resource = "*" },
      { Effect = "Allow", Action = ["servicequotas:GetServiceQuota"], Resource = "arn:aws:servicequotas:${var.aws_region}:${data.aws_caller_identity.current.account_id}:ec2/L-1216C47A" }
    ]
  })
}

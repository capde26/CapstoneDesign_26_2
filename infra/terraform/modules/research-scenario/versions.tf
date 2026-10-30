terraform {
  required_providers {
    aws = {
      source                = "hashicorp/aws"
      configuration_aliases = [aws.stage]
      version               = "~> 6.0"
    }
  }
}

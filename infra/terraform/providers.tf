provider "aws" {
  region = var.aws_region

  default_tags {
    tags = {
      Project     = var.project_name
      Environment = var.environment
      ManagedBy   = "Terraform"
    }
  }
}

# Stage creation must not depend on the caller's virtual TagResource permission.
# The HTTP API itself retains the project/environment tags.
provider "aws" {
  alias  = "stage"
  region = var.aws_region
}

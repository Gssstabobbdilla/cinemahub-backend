terraform {
  required_version = ">= 1.10.0"

  required_providers {
    archive = {
      source  = "hashicorp/archive"
      version = "~> 2.8"
    }
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
  }

  backend "s3" {}
}

provider "aws" {
  region = var.aws_region
}

provider "aws" {
  alias  = "us_east_1"
  region = "us-east-1"
}

module "cinemahub" {
  source = "../.."

  providers = {
    aws           = aws
    aws.us_east_1 = aws.us_east_1
  }

  project_name                            = var.project_name
  environment                             = var.environment
  aws_region                              = var.aws_region
  vpc_cidr                                = var.vpc_cidr
  public_subnets_cidr                     = var.public_subnets_cidr
  private_subnets_cidr                    = var.private_subnets_cidr
  db_name                                 = var.db_name
  db_engine                               = var.db_engine
  db_port                                 = var.db_port
  db_multi_az                             = var.db_multi_az
  db_publicly_accessible                  = var.db_publicly_accessible
  db_username                             = var.db_username
  db_engine_version                       = var.db_engine_version
  db_instance_class                       = var.db_instance_class
  db_allocated_storage_gb                 = var.db_allocated_storage_gb
  elasticache_node_type                   = var.elasticache_node_type
  lambda_runtime                          = var.lambda_runtime
  lambda_memory_size                      = var.lambda_memory_size
  lambda_timeout                          = var.lambda_timeout
  payment_simulation_outcome              = var.payment_simulation_outcome
  frontend_domain_name                    = var.frontend_domain_name
  notification_sender_email               = var.notification_sender_email
  operations_alert_email                  = var.operations_alert_email
  reservation_email_notifications_enabled = var.reservation_email_notifications_enabled
}

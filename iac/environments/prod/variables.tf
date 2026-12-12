variable "project_name" {
  description = "Nombre del proyecto"
  type        = string
  default     = "cinemahub"
}

variable "environment" {
  description = "Entorno de despliegue"
  type        = string
  default     = "prod"
}

variable "aws_region" {
  description = "Región AWS"
  type        = string
  default     = "us-east-2"
}

variable "vpc_cidr" {
  description = "Bloque CIDR de la VPC"
  type        = string
  default     = "10.0.0.0/16"
}

variable "public_subnets_cidr" {
  description = "CIDR de las subredes públicas"
  type        = list(string)
}

variable "private_subnets_cidr" {
  description = "CIDR de las subredes privadas"
  type        = list(string)
}

variable "db_name" {
  description = "Nombre de la base de datos RDS"
  type        = string
  default     = "cinema_db"
}

variable "db_engine" {
  description = "Motor de base de datos"
  type        = string
  default     = "postgres"
}

variable "db_port" {
  description = "Puerto de PostgreSQL"
  type        = number
  default     = 5432
}

variable "db_multi_az" {
  description = "Habilita Multi-AZ para RDS"
  type        = bool
  default     = false
}

variable "db_publicly_accessible" {
  description = "Permite acceso público a RDS"
  type        = bool
  default     = false
}

variable "db_username" {
  description = "Usuario administrador inicial de RDS"
  type        = string
  default     = "cinema_admin"
}

variable "db_engine_version" {
  description = "Versión de PostgreSQL"
  type        = string
  default     = "17.11"
}

variable "db_instance_class" {
  description = "Clase de instancia RDS"
  type        = string
  default     = "db.t3.micro"
}

variable "db_allocated_storage_gb" {
  description = "Almacenamiento inicial de RDS en GB"
  type        = number
  default     = 20
}

variable "lambda_runtime" {
  description = "Runtime configurable para las Lambdas Node.js"
  type        = string
  default     = "nodejs22.x"
}

variable "lambda_memory_size" {
  description = "Memoria predeterminada de Lambda en MB"
  type        = number
  default     = 128
}

variable "lambda_timeout" {
  description = "Tiempo máximo predeterminado de Lambda en segundos"
  type        = number
  default     = 15
}

variable "payment_simulation_outcome" {
  description = "Resultado de la simulación de pago en Lambda"
  type        = string
  default     = "APPROVED"

  validation {
    condition     = contains(["APPROVED", "REJECTED"], upper(var.payment_simulation_outcome))
    error_message = "payment_simulation_outcome debe ser APPROVED o REJECTED."
  }
}

variable "frontend_domain_name" {
  description = "Dominio propio del frontend"
  type        = string
  default     = ""
}

variable "notification_sender_email" {
  description = "Remitente de correos transaccionales"
  type        = string
  default     = "no-reply@cinemahubpe.com"
}

variable "operations_alert_email" {
  description = "Correo opcional para alertas operativas SNS"
  type        = string
  default     = ""

  validation {
    condition     = var.operations_alert_email == "" || can(regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", var.operations_alert_email))
    error_message = "operations_alert_email debe ser un correo válido o quedar vacío."
  }
}

variable "reservation_email_notifications_enabled" {
  description = "Activa el aviso de reserva recibida por correo"
  type        = bool
  default     = false
}

variable "elasticache_node_type" {
  description = "Tipo de nodo de ElastiCache para Redis en este entorno"
  type        = string
  default     = "cache.t4g.micro"
}

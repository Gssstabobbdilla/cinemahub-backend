# Infraestructura — Semana 9 - Apply/Destroy desde GitHub Actions

La idea de este trabajo es ver cómo podemos utilizar GitHub Actions para automatizar el ciclo de vida de nuestra infraestructura.

Se implementará workflows que permitan ejecutar las operaciones ´terraform apply´ y ´terraform destroy´ desde GitHub Actions, automatizando tanto la creación como la eliminación de los recursos de infraestructura.

Para hacer este trabajo, utilizaremos OIDC como mecanismo de autenticación entre GitHub Actions y aws. Esto nos permitirá obtener credenciales temporales sin necesidad de almacenar claves de acceso permanentes como secretos dentro de este repositorio.

## Flujo

- Push a `development`: `Terraform Plan - Dev` empaqueta las Lambdas Java, asume el rol de plan por OIDC y ejecuta `fmt`, `init`, `validate` y `plan`.
- `Terraform Apply - Dev`: el usuario selecciona `APPLY`. El job asume el rol de despliegue antes de generar el plan y aplica ese mismo archivo en el mismo run.
- `Terraform Destroy - Dev`: el usuario selecciona `PLAN_ONLY` para ver el plan o `DESTROY` para que el job genere y aplique el plan de destrucción. Ambos modos usan el rol de despliegue.
- Los tres workflows usan el entorno `dev`, OIDC, el mismo estado en S3 con bloqueo nativo por archivo y el grupo de concurrencia `terraform-dev`. Apply y Destroy exigen seleccionar la rama `development`.

## Revisión estática con Checkov

[Checkov IaC](.github/workflows/checkov.yml) analiza Terraform con los valores de [`terraform.tfvars.example` de dev](iac/environments/dev/terraform.tfvars.example) que usan los workflows de ese entorno. Los hallazgos sin excepción hacen fallar el job. El informe JUnit XML queda disponible en **Artifacts** cuando se genera.

### Excepciones por recurso

- `CKV_AWS_116` pide una DLQ en la función de notificaciones. En este flujo Lambda sondea SQS e invoca la función de forma síncrona. La cola fuente envía los mensajes que agotan sus reintentos a su DLQ mediante `redrive_policy`. El mapeo usa `ReportBatchItemFailures` para reintentar únicamente los mensajes fallidos cuando la función devuelve un resultado parcial. [Terraform de notificaciones](iac/notification_pipeline.tf) · [Invocaciones de Lambda desde SQS](https://docs.aws.amazon.com/lambda/latest/dg/with-sqs.html)
- `CKV2_AWS_5` marca el security group del proxy. `aws_db_proxy.cinemahub` referencia ese grupo en `vpc_security_group_ids`. El tipo `aws_db_proxy` queda fuera de las conexiones reconocidas por el check. [Terraform de RDS Proxy](iac/rds_proxy.tf) · [Regla de Checkov](https://github.com/bridgecrewio/checkov/blob/main/checkov/terraform/checks/graph_checks/aws/SGAttachedToResource.yaml)

### Controles pendientes

| Controles de Checkov | Condición para corregirlos |
| --- | --- |
| `CKV_AWS_115` · concurrencia reservada, 28 funciones | La cuota regional de Lambda debe permitir reservas y dejar la concurrencia sin reservar que exige AWS. Después se asigna el límite por función según la carga y la capacidad de sus dependencias. |
| `CKV_AWS_272` · firma de código, 28 funciones | El pipeline requiere una configuración de firma y publicar los paquetes firmados en un bucket privado de artefactos. |
| `CKV_AWS_18`, `CKV_AWS_86`, `CKV2_AWS_31` · logs de acceso | S3, CloudFront y WAF requieren destinos y configuraciones de entrega de logs. |
| `CKV_AWS_144`, `CKV_AWS_310` · replicación y failover | Se requiere un bucket en otra región y un origen secundario para CloudFront. |
| `CKV_AWS_191`, `CKV_AWS_31` · Redis | Cambiar a una clave KMS administrada por el cliente exige reemplazar el grupo. Activar AUTH exige coordinar el cambio con los clientes y la gestión de credenciales. El grupo ya tiene cifrado en reposo y TLS. |
| `CKV_AWS_117` · red de la Lambda de notificaciones | Mover la función a las subredes privadas requiere validar la conectividad de salida hacia SES y el comportamiento de los reintentos. |
| `CKV_AWS_374` · georrestricción de CloudFront | Hace falta definir qué países pueden acceder al frontend antes de aplicar restricciones de tráfico. |
| `CKV2_AWS_62` · eventos del bucket del frontend | Hace falta un evento de negocio y un destino que lo procese. El bucket actual sirve archivos estáticos. |

## Archivos

- `.github/workflows/terraform-apply.yml`
- `.github/workflows/terraform-destroy.yml`
- `iam/github-actions-plan-read-policy.json`
- `iam/github-actions-deploy-trust-policy.json`
- `iam/github-actions-deploy-policy.json`
- `iam/github-actions-deploy-domain-policy.json`

## 1. Validar e instalar la política de solo lectura al rol de plan

Ejecutar desde la raíz del repositorio, con PowerShell y el perfil AWS SSO administrador:

```powershell
aws sso login --profile ManuGott
$env:AWS_PROFILE = "ManuGott"
$env:AWS_PAGER = ""
aws sts get-caller-identity

aws accessanalyzer validate-policy `
  --policy-type IDENTITY_POLICY `
  --policy-document file://iam/github-actions-plan-read-policy.json `
  --region us-east-2 `
  --no-cli-pager
```

Revisa que no haya hallazgos de tipo `ERROR` antes de continuar. 

```powershell
aws iam create-policy `
  --policy-name lab09-github-actions-plan-read-policy `
  --description "Read-only Terraform plan access for CinemaHub dev" `
  --policy-document file://iam/github-actions-plan-read-policy.json

aws iam attach-role-policy `
  --role-name lab09-github-actions-dev `
  --policy-arn arn:aws:iam::829999272931:policy/lab09-github-actions-plan-read-policy
```

Después de confirmar que la nueva política está adjunta, quitar la política anterior que contenía permisos de escritura que ya no necesita el rol de plan:

```powershell
aws iam detach-role-policy `
  --role-name lab09-github-actions-dev `
  --policy-arn arn:aws:iam::829999272931:policy/lab09-github-actions-dev-policy
```

No borrar la política anterior en esta etapa; solo queda desasociada del rol de plan.

## 2. Validar y crear el rol de despliegue

Antes de crear la política:

```powershell
aws accessanalyzer validate-policy `
  --policy-type IDENTITY_POLICY `
  --policy-document file://iam/github-actions-deploy-policy.json `
  --region us-east-2 `
  --no-cli-pager
```

Revisa que no haya hallazgos de tipo `ERROR`. Luego crea el rol y la política:

```powershell
aws iam create-policy `
  --policy-name lab09-github-actions-deploy-dev-policy `
  --description "Scoped Terraform apply/destroy access for CinemaHub dev" `
  --policy-document file://iam/github-actions-deploy-policy.json

aws iam create-role `
  --role-name lab09-github-actions-deploy-dev `
  --description "GitHub Actions OIDC role for CinemaHub dev apply and destroy" `
  --max-session-duration 3600 `
  --assume-role-policy-document file://iam/github-actions-deploy-trust-policy.json

aws iam attach-role-policy `
  --role-name lab09-github-actions-deploy-dev `
  --policy-arn arn:aws:iam::829999272931:policy/lab09-github-actions-deploy-dev-policy

aws iam create-policy `
  --policy-name lab09-github-actions-deploy-domain-policy `
  --description "Route 53 and ACM permissions for CinemaHub dev domain" `
  --policy-document file://iam/github-actions-deploy-domain-policy.json

aws iam attach-role-policy `
  --role-name lab09-github-actions-deploy-dev `
  --policy-arn arn:aws:iam::829999272931:policy/lab09-github-actions-deploy-domain-policy
```

El trust policy limita la asunción al repositorio, usando su subject OIDC inmutable y el Environment `dev`
Verificar:

```powershell
aws iam get-role --role-name lab09-github-actions-deploy-dev --query "Role.Arn" --output text
aws iam list-attached-role-policies --role-name lab09-github-actions-deploy-dev --output table
aws iam list-attached-role-policies --role-name lab09-github-actions-dev --output table
```

El ARN esperado del nuevo rol es:

`arn:aws:iam::829999272931:role/lab09-github-actions-deploy-dev`

## 3. Incorporar los workflows al repositorio

Desde la raíz del repo:

```powershell
git status
git add iam/
git commit -m "feat(iam): separate terraform plan and deploy permissions"

git add .github/workflows/terraform-apply.yml .github/workflows/terraform-destroy.yml README.md
git commit -m "feat(ci): add manual terraform apply and destroy workflows"

git push origin development
```

Los archivos de workflow manual deben estar también en la rama predeterminada para que GitHub habilite `workflow_dispatch`. 

## 4. Ejecutar

- Apply: Actions → `Terraform Apply - Dev` → Run workflow → branch `development` → confirmation `APPLY`.
- Destroy: Actions → `Terraform Destroy - Dev` → Run workflow → branch `development` → `PLAN_ONLY` para revisar o `DESTROY` para ejecutar.

El plan aparece en el log del job. Al seleccionar `APPLY` o `DESTROY` al iniciar el workflow, el job genera y aplica su propio plan guardado. Una ejecución posterior con `DESTROY` recalcula el plan mostrado por una ejecución anterior con `PLAN_ONLY`.

En `DESTROY` el job desactiva la protección contra borrado únicamente para la instancia RDS de `dev` identificada en el plan. Si la ejecución falla y la instancia sigue disponible, el job intenta restablecer la protección. En `PLAN_ONLY` la protección sigue activa.

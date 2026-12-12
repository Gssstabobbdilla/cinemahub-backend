# Auditoría de CinemaHub frente al diagrama

**Alcance:** revisión estática de Terraform, GitHub Actions y el código del backend. La infraestructura de desarrollo fue destruida recientemente; este documento describe lo que el código volvería a crear, no un inventario de recursos activos en AWS.

## Resumen de correspondencia

| Parte del diagrama | Estado en el código | Evidencia y observación |
| --- | --- | --- |
| Región Ohio y VPC `10.0.0.0/16` | Coincide | `us-east-2`; VPC con DNS habilitado. |
| Dos zonas de disponibilidad | Coincide | Terraform toma dos AZ disponibles de `us-east-2a/b/c`. |
| Subredes públicas y privadas | Coincide | Públicas `10.0.1.0/24`, `10.0.2.0/24`; privadas `10.0.11.0/24`, `10.0.12.0/24`. |
| Internet Gateway y NAT | Coincide en forma | Un NAT Gateway por subred pública; cada subred privada enruta `0.0.0.0/0` a su NAT. El uso real de salida depende de que el Security Group permita el destino. |
| Route 53, CloudFront, S3 y WAF | Coincide parcialmente | Route 53 usa una zona preexistente y Terraform administra registros. CloudFront sirve S3 privado mediante OAC y termina asociado a WAF global en `us-east-1`. |
| API Gateway HTTP, Cognito y Lambdas | Coincide en recursos | Rutas públicas, autenticadas con JWT y de administración se conectan a Lambdas. El endpoint predeterminado público de API Gateway sigue habilitado y puede saltarse CloudFront/WAF. |
| Lambdas en subredes privadas | Coincide para la lógica principal | Lambdas de catálogo, reservas, asientos y administración tienen subredes privadas. La Lambda de notificaciones consume SQS fuera de la VPC. |
| RDS Proxy y PostgreSQL Multi-AZ | Coincide en el recurso efectivo | La instancia se configura con `multi_az = true`, lo que crea una instancia standby administrada por RDS. La variable `db_multi_az` existe, pero el recurso no la usa. |
| ElastiCache Redis replicado | Coincide | Un replication group con dos clusters, Multi-AZ y failover automático. El código de caché aparece en cartelera y en administración al crear películas. |
| Endpoints privados | Coincide parcialmente | Hay tres endpoints Interface: SQS, Secrets Manager y Cognito IdP. No hay endpoint privado de SES en Terraform. |
| SQS, DLQ, Lambda de notificaciones, SES y alertas | Coincide parcialmente | Cola de notificaciones con DLQ, Lambda consumidora, SES, alarmas CloudWatch y tema SNS. El envío a clientes está desactivado en `dev.tfvars.example`. |
| AWS Backup y KMS | Coincide | Plan diario de backup de RDS con retención de 14 días y llave KMS administrada por el proyecto. |
| Pasarela de pago externa | No implementada | La Lambda `realizar-pago` es un paquete Node.js vacío. El backend acepta `approved` en la petición y simula el resultado; no hay SDK, secreto ni webhook de proveedor. |

## Recorridos de red y puertos

| Origen → destino | Puerto/protocolo | Recorrido y notas |
| --- | --- | --- |
| Cliente → Route 53 | DNS UDP/TCP 53 | Resolución de nombre; no es una conexión de aplicación dentro de la VPC. |
| Cliente → CloudFront | TCP 443, HTTPS | Entrada pública; WAF inspecciona la distribución. |
| CloudFront → bucket S3 | TCP 443, HTTPS/SigV4 | Origen privado protegido por OAC y política del bucket. |
| CloudFront → API Gateway | TCP 443, HTTPS | CloudFront usa el endpoint regional de la API como origen y quita `/api` antes de reenviar la ruta. |
| API Gateway → Lambda | Invocación administrada por AWS | Integración de servicio; no es una conexión TCP directa entre subredes. |
| Lambda → RDS Proxy | TCP 5432, PostgreSQL/TLS | Egreso Lambda y entrada Proxy por referencia de Security Group. |
| RDS Proxy → RDS | TCP 5432, PostgreSQL/TLS | Egreso Proxy y entrada RDS por referencia de Security Group. |
| Lambda → ElastiCache | TCP 6379, Redis TLS | Permitido entre Security Groups; cartelera y creación de película reciben `REDIS_HOST`. |
| Lambda → endpoint SQS | TCP 443, HTTPS | Endpoint Interface en subredes privadas; usado para publicar mensajes. La lectura de SQS por el event source mapping la hace el servicio Lambda. |
| Lambda → endpoint Secrets Manager | TCP 443, HTTPS | Lectura del secreto de RDS por ruta privada. |
| Lambda de sincronización → endpoint Cognito IdP | TCP 443, HTTPS | Operaciones administrativas de grupos Cognito. Actualmente el SG adicional también se asigna a todas las Lambdas administrativas. |
| Lambda de pago → proveedor externo | Debería ser TCP 443, HTTPS vía NAT | No hay proveedor conectado ni permiso de salida a Internet en el SG actual; la integración no puede funcionar como está. |
| Lambda de notificaciones → SES público | TCP 443, HTTPS | La Lambda no está en la VPC y no hay endpoint SES privado; el código usa la API de SES. El envío a clientes está apagado en dev. |
| Lambda → CloudWatch Logs / CloudWatch → SNS | Integración administrada por AWS | La publicación de logs, métricas y alarmas no requiere una regla TCP entre subredes de la aplicación. |

Los Security Groups de Lambda no tienen entrada abierta. Las reglas explícitas permiten salida a Proxy `5432`, Redis `6379` y endpoints Interface `443`. El proveedor de pago necesita una salida HTTPS diseñada deliberadamente antes de integrarse.

## Hallazgos que impiden afirmar cumplimiento estricto

1. **API Gateway se puede invocar sin pasar por CloudFront/WAF.** `aws_apigatewayv2_api` no desactiva el endpoint `execute-api`. AWS mantiene ese endpoint habilitado por defecto; las rutas públicas de cartelera pueden omitir el WAF al invocar la URL regional directamente. Si se desactiva, también hay que cambiar el origen de CloudFront a un dominio personalizado de API Gateway; apagar solo el endpoint rompería el origen actual.
2. **Pago es simulado.** `realizar-pago` no integra una pasarela y el resultado aprobado/rechazado lo aporta actualmente la petición del backend.
3. **SES no coincide con el flujo activo dibujado.** El envío a clientes está configurado en `false` en desarrollo y no existe endpoint privado de SES. Activarlo requiere que SES permita enviar a destinatarios externos y completar la configuración de identidad/remitente.
4. **Multi-AZ no es controlable con la variable declarada.** La instancia está fijada en `true` y la variable `db_multi_az` en false queda ignorada; conviene tener una única fuente de verdad para que el código explique el costo y la topología.
5. **Permiso de Cognito más amplio en red de lo necesario.** El Security Group de salida al endpoint Cognito se agrega al conjunto de Lambdas administrativas; debe limitarse a la función que sincroniza usuarios/roles.
6. **No hay verificación de recursos activos.** La auditoría confirma definiciones fuente; no valida estado actual de AWS porque el stack fue destruido y el acceso SSO no está disponible en esta sesión.

## GitHub Actions: Infracost, Checkov y `apply`

### Workflows añadidos

- `checkov.yml`: análisis automático de `iac/` al abrir/actualizar PR hacia `development`, al hacer push de cambios IaC y bajo ejecución manual. Los hallazgos fallan el job (`soft_fail: false`) para que no se oculten problemas.
- `infracost.yml`: calcula diferencia de costo y deja comentario en PR; al hacer push a `development` actualiza el costo base. No inicializa el backend remoto ni necesita permisos AWS. Requiere el secreto de repositorio `INFRACOST_CLI_AUTHENTICATION_TOKEN`. Los PR de forks se omiten porque GitHub no entrega secretos a ese flujo.

### Revisión estática del Apply

- El workflow manual usa el environment `dev`, `contents: read` e `id-token: write`; asume el rol de despliegue con `vars.AWS_DEPLOY_ROLE_ARN` y usa `AWS_REGION` y `TF_STATE_BUCKET`.
- La política OIDC del repositorio contiene el subject inmutable `repo:Gssstabobbdilla@263110807/cinemahub-backend@1327085239:environment:dev`, coherente con el formato de owner/repository IDs que GitHub usa para repositorios configurados con subject inmutable.
- El Apply ejecuta `terraform init`, genera un plan guardado y aplica ese mismo plan. La concurrencia de `terraform-dev` evita que los flujos de plan/apply/destroy cambien juntos el mismo state.
- Las políticas JSON locales ya contienen permisos que correspondían a fallos anteriores: lectura de configuración de aceleración del bucket S3, `rds:ModifyDBProxyTargetGroup`, `iam:PassRole` para monitoreo y `lambda:GetEventSourceMapping`.
- **No se puede certificar que el Apply vaya a funcionar solo leyendo esos JSON.** Varias políticas IAM de GitHub se administran fuera de este Terraform; las modificaciones locales no actualizan automáticamente las versiones adjuntas al rol. En esta sesión no se pudieron consultar AWS ni simular la política efectiva. Antes del próximo Apply hay que confirmar que la versión predeterminada activa de cada política administrada en AWS contiene estos cambios y está adjunta a `AWS_DEPLOY_ROLE_ARN`.
- En el repositorio no hay un archivo local con el mismo nombre que la política base `lab09-github-actions-deploy-dev-policy` vista anteriormente en IAM; `github-actions-deploy-policy.json` podría ser su equivalente, pero esa relación debe confirmarse para que el repositorio sea la fuente reproducible de permisos.
- La lista de políticas compartida anteriormente incluía una política `cleanup` en el rol de despliegue. Si continúa adjunta, ese mismo rol usado por Apply también tiene permisos de borrado; separar el rol/entorno de Destroy reduciría el alcance de un error o ejecución no deseada.

Se validó que los nueve archivos IAM JSON del directorio `iam/` se pueden parsear. La comprobación local `terraform fmt -check -recursive` no pudo iniciarse: Windows bloqueó el ejecutable Terraform con una política de control de aplicaciones. Checkov no está instalado localmente, por lo que el primer resultado real vendrá del workflow al publicarse.

### Orden recomendado de trabajo

1. Publicar y ejecutar los dos análisis automáticos; revisar primero los resultados reales de Checkov y los costos que reconoce Infracost.
2. Sin ejecutar Apply, sincronizar los JSON correctos con las versiones predeterminadas de las políticas IAM en AWS y verificar que estén adjuntas al rol de despliegue.
3. Corregir la exposición directa de API Gateway y permitir solo la salida de red que necesitará el proveedor de pago.
4. Definir una pasarela de pago real y decidir si SES debe usar endpoint privado o continuar mediante salida HTTPS.
5. Hacer que `db_multi_az` gobierne el ajuste que ya representa el diagrama, y restringir el SG Cognito a la Lambda que lo necesita.
6. Cuando esos cambios estén revisados, producir y leer un plan. El Apply solo debe ejecutarse después de aprobar el número de recursos y costo previsto.

# CinemaHub — sistema de reservas de cine en AWS

CinemaHub es una aplicación web para consultar películas y funciones, revisar la disponibilidad de butacas, reservar asientos y gestionar órdenes de compra. El proyecto combina un backend Java con una capa serverless desplegable en AWS, y una interfaz Angular.

- **Clientes** consultan la cartelera, las funciones y la disponibilidad de asientos.
- **Usuarios autenticados** gestionan reservas, órdenes, productos y pagos simulados.
- **Administradores** administran el catálogo de cines, salas, funciones, películas, productos, promociones y usuarios.
- Las reservas retienen temporalmente los asientos durante **10 minutos**. Un proceso programado revisa las reservas vencidas y libera los asientos.
- El pago se **simula desde el backend** con resultado aprobado o rechazado. El proyecto no integra una pasarela ni procesa tarjetas reales.

El informe plantea escenarios de demanda de 10 000–12 000 usuarios concurrentes y hasta cerca de 40 000 en una situación extraordinaria.  Las cifras de estimación y sus límites están en [docs/costos.md](docs/costos.md).

## Arquitectura actual

![Diagrama](docs/diagrama_infra.png)

## Cómo funciona

| # | Paso |
|---|------|
| 1 | El cliente abre el frontend estático servido por **CloudFront** desde un bucket **S3 privado**. El **WAF** protege la distribución. |
| 2 | La interfaz utiliza **Cognito** para registrar e iniciar sesión; el token JWT acompaña las solicitudes a las rutas protegidas. |
| 3 | CloudFront enruta las solicitudes `/api/*` a **API Gateway HTTP API**. Las rutas públicas y protegidas se configuran por separado; las rutas privadas requieren JWT de Cognito. |
| 4 | API Gateway invoca funciones **Lambda Java 21**. Los handlers implementados atienden operaciones de cartelera, funciones, reservas, órdenes y productos según las rutas configuradas en Terraform. |
| 5 | Las funciones acceden a **PostgreSQL en RDS mediante RDS Proxy**. **ElastiCache Redis** se usa como caché del catálogo. |
| 6 | Al crear una reserva se bloquean los asientos por 10 minutos. **EventBridge** invoca cada minuto la función de expiración para marcar reservas vencidas y liberar sus asientos. El flujo también comprueba vencimientos antes de permitir pasos posteriores. |
| 7 | El pago de la orden se registra con una respuesta simulada por el backend; el resultado no proviene de un proveedor externo. |
| 8 | Cuando las notificaciones por correo están habilitadas, la reserva creada se envía a **SQS** y la función de notificaciones entrega el mensaje con **SES**. La notificación interna de pago aprobado se almacena en la aplicación. |
| – | **CloudWatch** conserva logs y alarmas operativas; **SNS** puede distribuir avisos de operación. **KMS** cifra los datos configurados y **AWS Backup** conserva copias de RDS. |

## Estructura del repositorio

```text
backend/                         Aplicación Spring Boot y handlers Java para Lambda
frontend/cinemahub-frontend/     Aplicación web Angular
  src/                           Componentes, páginas, servicios y configuración por entorno
iac/                             Módulo Terraform compartido y recursos de CinemaHub
  environments/dev/              Raíz Terraform y variables de desarrollo
  environments/prod/             Raíz Terraform y variables de producción
docs/                            Documentación de arquitectura y estimación de costos
iam/                             Políticas IAM usadas por los workflows de infraestructura
.github/workflows/               Flujos de Checkov, Infracost, apply y destroy
API_CONTRACT.md                  Rutas, payloads y estado conocido de integración
docker-compose.yml               PostgreSQL local para desarrollo
```

## Entornos

Los dos entornos se ejecutan en `us-east-2` y tienen dos subredes públicas y dos privadas distribuidas en dos zonas. Cada entorno define dos NAT Gateways, tres endpoints de interfaz (SQS, Cognito IDP y Secrets Manager), RDS, RDS Proxy, dos nodos Redis, WAF y recursos de monitoreo.

| Configuración | DEV | PROD |
|---|---|---|
| Rama usada por el workflow de despliegue | `development` | `main` |
| PostgreSQL | `db.t3.micro`, Single-AZ | `db.t3.small`, Multi-AZ |
| Redis | 2 × `cache.t4g.micro` | 2 × `cache.t4g.small` |
| Dominio personalizado en variables de ejemplo | `cinemahubpe.com` | Sin dominio personalizado |
| Correo de reservas en variables de ejemplo | Habilitado | Deshabilitado |
| Resultado inicial del pago simulado | `APPROVED` | `APPROVED` |
| Retención configurada para copias de RDS | 14 días | 14 días |

La tabla refleja los archivos versionados `terraform.tfvars.example`; los `terraform.tfvars` locales, si existen, pueden tener otros valores. PROD tiene mayor capacidad de instancia y Multi-AZ para PostgreSQL, pero esto no acredita por sí solo los escenarios de concurrencia del informe. Consulta el [detalle de costos](docs/costos.md); el subtotal publicado allí es parcial, no el total de la factura.

## Requisitos

- [Java 21](https://adoptium.net/) y Maven Wrapper (`backend/mvnw` o `backend/mvnw.cmd`).
- [Node.js y npm](https://nodejs.org/) para instalar dependencias, ejecutar y compilar el frontend.
- [Docker Compose](https://docs.docker.com/compose/) para la base de datos local.
- [Terraform](https://developer.hashicorp.com/terraform/install) 1.16.5 para coincidir con los workflows.
- [AWS CLI v2](https://aws.amazon.com/cli/) y credenciales AWS para operar Terraform localmente.
- Para despliegues de GitHub Actions: variables `AWS_REGION`, `TF_STATE_BUCKET`, `AWS_DEPLOY_ROLE_ARN` y el entorno GitHub correspondiente (`dev` o `prod`). El costo automatizado también requiere el secreto `INFRACOST_CLI_AUTHENTICATION_TOKEN`.

## Desarrollo local

En una terminal, desde la raíz del repositorio, inicia PostgreSQL:

```powershell
docker compose up -d postgres
docker cp backend\src\main\resources\schema.sql cinema_postgres:/tmp/schema.sql
docker compose exec -T postgres psql -U cinema_user -d cinema_db -f /tmp/schema.sql
docker cp backend\src\main\resources\data.sql cinema_postgres:/tmp/data.sql
docker compose exec -T postgres psql -U cinema_user -d cinema_db -f /tmp/data.sql
```

En otra terminal, ejecuta Spring Boot:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

El backend local usa `http://localhost:8080`. Las credenciales del contenedor y el secreto JWT definidos en los archivos de desarrollo son **solo para uso local**; no deben reutilizarse en AWS ni en un despliegue real.

En una tercera terminal, inicia Angular:

```powershell
cd frontend\cinemahub-frontend
npm ci
npm start
```

La interfaz queda disponible en `http://localhost:4200` y la configuración de desarrollo apunta a `http://localhost:8080/api`. Los identificadores locales de User Pool y App Client de Cognito están vacíos en el entorno Angular; para probar autenticación con Cognito hay que configurarlos. El flujo local de Spring y el flujo JWT de Cognito utilizado en AWS no deben suponerse integrados sin esa configuración.

Para compilar el paquete Java usado por Terraform:

```powershell
cd backend
.\mvnw.cmd -B -Paws-lambda -DskipTests clean package
```

## Pruebas y compilación

Backend:

```powershell
cd backend
.\mvnw.cmd test
```

Frontend:

```powershell
cd frontend\cinemahub-frontend
npm test
npm run build
```

Las pruebas locales verifican el código del backend/frontend. No sustituyen pruebas de carga ni validan disponibilidad, tiempos de respuesta o capacidad para los escenarios de demanda del informe.

## Infraestructura con Terraform

Cada entorno tiene su propia raíz y clave de estado en S3. Los workflows usan bloqueo nativo con `use_lockfile = true`.

| Entorno | Directorio | Clave de estado |
|---|---|---|
| DEV | `iac/environments/dev/` | `lab09/dev/terraform.tfstate` |
| PROD | `iac/environments/prod/` | `lab09/prod/terraform.tfstate` |

Los despliegues recomendados se ejecutan manualmente desde **GitHub Actions**:

1. Para DEV, selecciona la rama `development` y ejecuta **Aplicar Terraform - Desarrollo** con `APLICAR`.
2. Para PROD, selecciona la rama `main` y ejecuta **Aplicar Terraform - Producción** con `APLICAR`.
3. Revisa la identidad de AWS, el plan y las salidas de Terraform en el job.

Los workflows generan un plan guardado y aplican ese mismo plan en la ejecución. Autentican con AWS mediante OIDC y no guardan claves de acceso permanentes en GitHub. Requieren que las variables de Actions y los roles/permisos IAM estén configurados previamente.

Para planificar o destruir se utilizan los workflows separados **Destruir infraestructura - Desarrollo** y **Destruir infraestructura - Producción**. `SOLO_PLAN` genera el resumen sin cambiar recursos; `DESTRUIR` ejecuta la eliminación. PROD está limitado a `main`; revisa el plan y el entorno antes de ejecutar cualquier destrucción. La destrucción de recursos no equivale a cancelar cargos de elementos ajenos al estado Terraform o datos retenidos fuera de él.

## Revisiones automatizadas

| Workflow | Cuándo se ejecuta | Qué revisa |
|---|---|---|
| [Validar Terraform](.github/workflows/terraform-validate.yml) | Push y pull request a `development` o `main`, si cambia `iac/`; también manualmente | Comprueba el formato e inicializa y valida la configuración de DEV y PROD sin acceder a AWS. |
| [Checkov](.github/workflows/checkov.yml) | Push y pull request a `development` o `main`, si cambia `iac/`; también manualmente | Configuraciones Terraform en DEV y PROD. Los hallazgos configurados como errores hacen fallar el job; el informe JUnit se guarda como artefacto. |
| [Infracost](.github/workflows/infracost.yml) | Push y pull request a `development` o `main`, si cambia `iac/`; también manualmente | Diferencia de costos en pull requests y línea base por entorno en cada rama. Requiere el token de Infracost. |
| Aplicar DEV / PROD | Solo manual; `development` para DEV y `main` para PROD | Compila el paquete Lambda, valida Terraform, genera un plan y lo aplica si la confirmación coincide. |
| Destruir DEV / PROD | Solo manual; cada workflow está limitado a su rama/entorno | Muestra plan o elimina la infraestructura con la confirmación explícita `DESTRUIR`. |


## Documentación relacionada

- [Contrato de la API](API_CONTRACT.md)
- [Auditoría de correspondencia entre diagrama e infraestructura](docs/auditoria-diagrama-arquitectura.md)
- [Estimación de costos](docs/costos.md)

# CinemaHub — sistema de reservas de cine en AWS (Terraform)

Aplicación web para consultar la cartelera y reservar entradas de cine. El proyecto integra un frontend Angular, un backend Java y una infraestructura declarada con Terraform para los entornos **DEV y PROD**.

- **Clientes** consultan películas, funciones y disponibilidad de asientos.
- **Usuarios** inician sesión, reservan asientos, consultan sus reservas y crean órdenes con productos.
- **Administradores** gestionan la información de cines, salas, funciones, películas, productos, promociones y usuarios.
- Las reservas mantienen los asientos ocupados durante **10 minutos**. Un proceso programado expira las reservas vencidas y libera los asientos.
- El pago se **simula desde el backend** con un resultado aprobado o rechazado. No se integra una pasarela de pagos real.

La arquitectura se despliega y administra con **GitHub Actions y Terraform**. Los escenarios de 10 000–12 000 usuarios concurrentes y hasta cerca de 40 000 en un pico extraordinario son supuestos de diseño del informe; no son resultados de capacidad medidos.

```mermaid
flowchart LR
    U[Cliente] -->|HTTPS| R53[Route 53 si se configura dominio]
    R53 --> CF[CloudFront]
    WAF[WAF] -. protege .-> CF
    CF --> S3[S3 privado: frontend]
    CF -->|/api| API[API Gateway HTTP API]
    API -->|rutas protegidas| COG[Cognito JWT]
    API --> L[Funciones Lambda de negocio]

    subgraph VPC[ VPC 10.0.0.0/16 - dos zonas ]
      NATa[NAT Gateway AZ-a]
      NATb[NAT Gateway AZ-b]
      NATa --> IGW[Internet Gateway]
      NATb --> IGW
      L --> RP[RDS Proxy]
      RP --> DB[(RDS PostgreSQL primario)]
      RP --> REDIS[ElastiCache Redis]
      SQSep[Endpoint SQS]
      SMep[Endpoint Secrets Manager]
      COGep[Endpoint Cognito IDP]
      L -. mensajes .-> SQSep
      L -. identidad .-> COGep
      L -. credenciales .-> SMep
    end

    SQSep --> Q[SQS]
    SMep --> SM[Secrets Manager]
    COGep --> COG
    Q --> NL[Lambda de notificaciones]
    Q -. reintentos agotados .-> DLQ[DLQ]
    NL --> SES[SES]
    SES --> MAIL[Correo al cliente]
    EV[EventBridge cada minuto] --> EX[Lambda de expiración]
    EX --> RP
    L -. métricas y logs .-> CW[CloudWatch]
    NL -. métricas y logs .-> CW
    CW --> SNS[SNS: alertas operativas]
    DB -. respaldo .-> BK[AWS Backup]
    KMS[KMS] -. cifrado .-> DB
    PAY[Pago simulado en backend] -. no hay pasarela externa .-> L
```

## Cómo funciona

| # | Paso |
|---|------|
| 1 | El cliente ingresa por HTTPS mediante el dominio configurado en **Route 53** (opcional en PROD). **CloudFront** sirve el frontend desde un bucket **S3 privado**; el **WAF** protege la distribución. |
| 2 | El frontend consulta la cartelera y las funciones. Para las rutas protegidas, el usuario inicia sesión con **Cognito** y envía su JWT. |
| 3 | CloudFront reenvía `/api/*` a **API Gateway HTTP API**. Las rutas se configuran como públicas o protegidas con el autorizador JWT de Cognito. |
| 4 | API Gateway invoca las **funciones Lambda Java** asociadas a cada ruta. La configuración cubre cartelera, funciones, asientos, reservas, órdenes, productos y operaciones administrativas. |
| 5 | Las funciones leen y escriben datos en **RDS PostgreSQL** a través de **RDS Proxy**. **ElastiCache Redis** proporciona la caché configurada para el catálogo. |
| 6 | Al reservar, los asientos se mantienen por 10 minutos. **EventBridge** invoca cada minuto la función de expiración, que marca vencidas las reservas pendientes y libera sus asientos. |
| 7 | La función de pago genera un resultado de prueba (`APPROVED` o `REJECTED`) desde la configuración del servidor. No se envían datos de tarjeta a un proveedor externo. |
| 8 | Cuando el correo está habilitado, la reserva se envía a **SQS** y una Lambda de notificaciones la procesa mediante **SES**. Los mensajes que superan sus reintentos van a la DLQ. |
| – | **CloudWatch** concentra logs y alarmas; **SNS** distribuye alertas operativas. **Secrets Manager**, **KMS** y **AWS Backup** participan en la gestión de credenciales, cifrado y respaldos. |

Las funciones se conectan a recursos privados en una VPC con subredes en dos zonas de disponibilidad. La configuración crea NAT Gateways y endpoints privados para SQS, Cognito y Secrets Manager. El frontend de S3 solo recibe lecturas desde CloudFront.

## Estructura

```text
backend/                         Aplicación Spring Boot y handlers Java para Lambda
frontend/cinemahub-frontend/     Aplicación Angular
iac/                             Módulo Terraform compartido
  environments/dev/              Raíz Terraform de desarrollo
  environments/prod/             Raíz Terraform de producción
docs/                            Costos y auditoría de arquitectura
.github/workflows/               Plan, apply, destroy, Checkov e Infracost
iam/                             Políticas IAM para los workflows de Terraform
API_CONTRACT.md                  Rutas, entradas, respuestas y estado de integración
docker-compose.yml               PostgreSQL para desarrollo local
```

| | DEV | PROD |
|---|---|---|
| Región | `us-east-2` | `us-east-2` |
| VPC | `10.0.0.0/16` | `10.0.0.0/16` en una VPC independiente |
| Subredes | 2 públicas y 2 privadas en 2 zonas | 2 públicas y 2 privadas en 2 zonas |
| NAT Gateways | 2 | 2 |
| RDS PostgreSQL | `db.t3.micro`, Single-AZ | `db.t3.small`, Multi-AZ |
| ElastiCache Redis | 2 nodos `cache.t4g.micro` | 2 nodos `cache.t4g.small` |
| Correo de reservas | Activado en el ejemplo | Desactivado en el ejemplo |
| Dominio personalizado | `cinemahubpe.com` en el ejemplo | Vacío en el ejemplo |
| Resultado de pago simulado | `APPROVED` | `APPROVED` |
| Backup RDS | Diario, retención de 14 días | Diario, retención de 14 días |

Los valores de la tabla corresponden a `terraform.tfvars.example`. Un `terraform.tfvars` local puede cambiar estos valores y no se publica en el repositorio.

## Requisitos

- [Terraform](https://developer.hashicorp.com/terraform/install) **1.16.5**, la versión usada por los workflows.
- [AWS CLI v2](https://aws.amazon.com/cli/) y permisos AWS para operar los entornos.
- GitHub Actions configurado con las variables `AWS_REGION`, `TF_STATE_BUCKET` y el ARN del rol OIDC requerido por el workflow.
- Java 21 y Maven Wrapper para construir el backend y el paquete de Lambda.
- Node.js y npm para desarrollar y compilar el frontend.
- Docker Compose para ejecutar PostgreSQL localmente.
- El secreto `INFRACOST_CLI_AUTHENTICATION_TOKEN` para los cálculos automáticos de Infracost.

## Despliegue (GitHub Actions)

El flujo de integración continua analiza los cambios de infraestructura. El plan de DEV también se genera al hacer push a `development`. Los despliegues se ejecutan desde **Actions**, con una confirmación manual y autenticación OIDC; no se almacenan claves AWS permanentes en el repositorio.

1. **DEV:** abre la rama `development` y ejecuta `Aplicar Terraform - Desarrollo`; selecciona `APLICAR`.
2. **PROD:** abre la rama `main` y ejecuta `Aplicar Terraform - Producción`; selecciona `APLICAR`.
3. Revisa el resumen, la identidad AWS y las salidas del job.

Cada apply compila el paquete Java para Lambda, verifica formato y configuración Terraform, inicia el backend S3, genera el plan y aplica ese mismo plan. Los workflows usan los valores versionados de `terraform.tfvars.example`.

Variables requeridas en GitHub Actions:

| Variable | Uso |
|---|---|
| `AWS_REGION` | Región principal (`us-east-2`) |
| `TF_STATE_BUCKET` | Bucket existente para los estados remotos |
| `AWS_ROLE_ARN` | Rol OIDC usado por el plan automático de DEV |
| `AWS_DEPLOY_ROLE_ARN` | Rol OIDC usado por apply y destroy manuales |
| `INFRACOST_CLI_AUTHENTICATION_TOKEN` | Secreto necesario para Infracost |

Los workflows de apply y destroy requieren los entornos GitHub `dev` y `prod` configurados con las variables correspondientes. El rol OIDC y sus políticas deben existir antes de ejecutar el pipeline; sus políticas de referencia están en `iam/`.

### Desarrollo local

Desde la raíz, inicia PostgreSQL y carga el esquema y los datos de demostración. La aplicación no ejecuta `schema.sql` automáticamente:

```powershell
docker compose up -d postgres
docker cp backend\src\main\resources\schema.sql cinema_postgres:/tmp/schema.sql
docker compose exec -T postgres psql -U cinema_user -d cinema_db -f /tmp/schema.sql
docker cp backend\src\main\resources\data.sql cinema_postgres:/tmp/data.sql
docker compose exec -T postgres psql -U cinema_user -d cinema_db -f /tmp/data.sql
```

En otra terminal, inicia el backend:

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

En una tercera terminal, inicia Angular:

```powershell
cd frontend\cinemahub-frontend
npm ci
npm start
```

La interfaz local usa `http://localhost:4200` y el backend `http://localhost:8080`. Los archivos locales contienen credenciales y valores de demostración: no reutilizarlos en AWS ni en producción. Los identificadores Cognito de la configuración Angular local están vacíos; para probar ese flujo hay que configurarlos.

### Probar

Pruebas unitarias y compilación:

```powershell
cd backend
.\mvnw.cmd test

cd ..\frontend\cinemahub-frontend
npm test
npm run build
```

Construcción del artefacto Java que Terraform publica en Lambda:

```powershell
cd backend
.\mvnw.cmd -B -Paws-lambda -DskipTests clean package
```

El [contrato API](API_CONTRACT.md) detalla operaciones, autenticación requerida y estado de integración. Las pruebas unitarias no sustituyen pruebas de carga para los escenarios de concurrencia del informe.

## Destruir

La eliminación también se realiza desde GitHub Actions con workflows separados para cada entorno:

- DEV: `Destruir infraestructura - Desarrollo`, desde `development`.
- PROD: `Destruir infraestructura - Producción`, desde `main`.

Selecciona `SOLO_PLAN` para generar un resumen sin modificar AWS o `DESTRUIR` para aplicar el plan de destrucción. PROD usa `SOLO_PLAN` como opción inicial. Revisa cuidadosamente el entorno y el plan antes de confirmar la eliminación.

El estado remoto de Terraform permanece en el bucket S3 después del destroy. Los recursos externos al estado y los datos retenidos fuera de los recursos destruidos pueden seguir generando cargos.

## Costos

La estimación detallada está en [docs/costos.md](docs/costos.md). El subtotal cuantificado de red, WAF, alarmas y KMS es **127,40 USD por entorno al mes** con 730 horas de operación. Es una base parcial: no incluye RDS, RDS Proxy, ElastiCache, respaldos ni consumo variable, por lo que no debe leerse como costo mensual total.

Los dos entornos comparten el mismo subtotal de componentes de red y seguridad; PROD aumenta la clase de RDS y Redis y habilita Multi-AZ para RDS. Los costos reales dependen del tiempo aprovisionado, almacenamiento, tráfico, logs y solicitudes medidos.

## Cambios y decisiones respecto al diagrama

- **Pago:** el diagrama conserva el rótulo “pasarela pago”, pero el alcance acordado es una simulación ejecutada desde el backend. No hay integración con una pasarela ni cobro real.
- **RDS Multi-AZ:** el diagrama muestra instancia primaria y standby. En Terraform, DEV es Single-AZ; PROD es Multi-AZ. La réplica standby corresponde a PROD.
- **Redis:** Terraform define Redis OSS con dos nodos y failover Multi-AZ en ambos entornos.
- **Correo:** el flujo SQS → Lambda → SES existe en la infraestructura. El ejemplo de DEV lo habilita y el de PROD lo deja deshabilitado; SES también puede estar limitado por sandbox.
- **Endpoints:** Terraform crea endpoints de interfaz para SQS, Cognito IDP y Secrets Manager. Si el diagrama muestra solo SQS y Secrets Manager, falta dibujar el endpoint de Cognito para que coincida.
- **Dominio:** DEV configura un dominio personalizado; PROD usa el dominio predeterminado de CloudFront en el ejemplo. La zona de Route 53 debe existir previamente.
- **Capacidad:** las cifras de usuarios del informe son escenarios de dimensionamiento. Sin pruebas de carga no se deben presentar como capacidad validada.

## Estado del proyecto

| Parte | Estado actual |
|---|---|
| Aplicación | Backend Spring Boot, frontend Angular y handlers Java para operaciones integradas con Lambda. |
| Reservas | Retención de asientos por 10 minutos y expiración programada cada minuto en el flujo AWS. |
| Pago | Simulado en backend con resultado configurable; no usa proveedor de pagos externo. |
| Notificaciones | Pipeline SQS/SES configurado para avisos de reserva; habilitado en DEV y desactivado en PROD por defecto. |
| Infraestructura | Terraform con raíces independientes `iac/environments/dev` y `iac/environments/prod`. |
| CI/CD | Plan automático de DEV al hacer push a `development`; apply y destroy manuales por entorno con GitHub Actions. |
| Seguridad de IaC | Checkov analiza Terraform en cambios hacia `development` y `main`; Infracost estima costos de ambos entornos. |
| Capacidad | Los escenarios de concurrencia del informe están pendientes de validación mediante pruebas de carga. |

La configuración de rutas en Terraform y la existencia de handlers en el repositorio no significan que cada operación esté desplegada o validada. Consulta [API_CONTRACT.md](API_CONTRACT.md) para distinguir implementado, integrado y pendiente.

## Seguridad

El acceso público del frontend pasa por CloudFront y el bucket S3 permanece privado. Las rutas protegidas de API Gateway validan JWT de Cognito; las funciones acceden a PostgreSQL a través de RDS Proxy y los secretos de base de datos se administran con Secrets Manager. Terraform configura cifrado con KMS, grupos de seguridad para conexiones privadas, backups de RDS y logs/alarms de CloudWatch.

GitHub Actions obtiene credenciales temporales mediante OIDC. Los roles IAM deben limitarse al repositorio, rama y entorno que correspondan. Los valores locales, tokens, contraseñas y archivos `terraform.tfvars` no deben versionarse.

## Automatización con GitHub Actions

| Workflow | Disparador | Qué hace | Requiere AWS |
|---|---|---|---|
| `deploy.yml` — Terraform Desarrollo | Push a `development` | Construye el paquete Java y ejecuta formato, init, validate y plan de DEV. No aplica cambios. | Sí, rol OIDC de plan y bucket remoto |
| `terraform-apply.yml` — Aplicar Desarrollo | Manual desde `development`, confirmación `APLICAR` | Genera y aplica el plan de DEV. | Sí, rol de despliegue |
| `terraform-apply-prod.yaml` — Aplicar Producción | Manual desde `main`, confirmación `APLICAR` | Genera y aplica el plan de PROD. | Sí, rol de despliegue |
| `terraform-destroy.yml` — Destruir Desarrollo | Manual desde `development` | `SOLO_PLAN` resume el plan; `DESTRUIR` elimina DEV. | Sí, rol de despliegue |
| `terraform-destroy-prod.yml` — Destruir Producción | Manual desde `main` | `SOLO_PLAN` resume el plan; `DESTRUIR` elimina PROD. | Sí, rol de despliegue |
| `checkov.yml` — Checkov | Push/PR a `development` o `main` cuando cambia `iac/`; también manual | Analiza Terraform y publica resultado JUnit como artefacto. | No |
| `infracost.yml` — Infracost | Push/PR a `development` o `main` cuando cambia `iac/`; también manual | Compara costos en PR y actualiza la línea base del entorno correspondiente. | No; requiere token de Infracost |

La ejecución en ramas de desarrollo y producción se mantiene separada. Los grupos de concurrencia `terraform-dev` y `terraform-prod` evitan que dos ejecuciones modifiquen el mismo estado al mismo tiempo.

## Estado remoto de Terraform (S3)

Cada entorno usa el bucket indicado por `TF_STATE_BUCKET` y una clave independiente:

| Entorno | Clave en el bucket |
|---|---|
| DEV | `lab09/dev/terraform.tfstate` |
| PROD | `lab09/prod/terraform.tfstate` |

Los workflows inicializan el backend con cifrado y bloqueo nativo de Terraform en S3 (`use_lockfile = true`). El bucket debe crearse y protegerse antes de ejecutar apply o destroy; no lo crea el módulo de cada entorno.

## Autenticación de GitHub Actions con AWS (OIDC)

GitHub Actions solicita credenciales temporales de AWS con OIDC. No se guardan access keys permanentes en GitHub. El repositorio contiene políticas de referencia bajo `iam/`; los roles, su política de confianza OIDC y el bucket remoto tienen que estar creados en la cuenta y sus ARN/configuración deben registrarse como variables de Actions.

- El workflow de plan de DEV usa `AWS_ROLE_ARN`.
- Apply y destroy de DEV y PROD usan `AWS_DEPLOY_ROLE_ARN` y los entornos GitHub `dev`/`prod`.
- `AWS_REGION` debe ser `us-east-2` y `TF_STATE_BUCKET` debe apuntar al bucket que contiene ambos estados.
- Infracost utiliza el secreto `INFRACOST_CLI_AUTHENTICATION_TOKEN`.
- Checkov y la validación estática no asumen un rol AWS.

Si una ejecución falla al asumir el rol, revisa el `sub` OIDC autorizado en la política de confianza, la rama elegida, el entorno GitHub y los permisos IAM requeridos por el workflow.

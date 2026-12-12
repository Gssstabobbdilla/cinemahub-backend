# Estimación de costos mensuales de CinemaHub

## 1. Alcance y lectura 

La infraestructura permanece facturable mientras los recursos estén desplegados, incluso si la aplicación no recibe solicitudes. Para los componentes permanentes se usa un mes de **730 horas**. El costo final se expresa como:

```text
Costo mensual = cargos por tiempo aprovisionado
              + cargos por almacenamiento y respaldos
              + cargos por solicitudes, datos y registros
              + impuestos y cargos externos aplicables
```

No se presenta un total mensual cerrado porque estamos considerando usuarios diarios, concurrencia y supuestos de conversión, pero no llamadas API por sesión, usuarios distintos autenticados al mes, volumen de logs, transferencia real, tamaño/cambio de la base de datos ni volumen de respaldos. Además, precios como RDS, ElastiCache y RDS Proxy deben verificarse en la calculadora de AWS con la región, motor y opción de compra seleccionados.

## 2. Subtotal mensual de componentes con tarifa 

Esta tabla es un **subtotal parcial por entorno**, no el costo total de operación. Usa las tarifas unitarias incluidas en la plantilla compartida para NAT, IPv4, endpoints, alarmas y WAF, y el precio de la llave KMS de referencia. Para WAF se cuenta el precio vigente antes del cambio anunciado para febrero de 2027: una ACL y cuatro grupos de reglas administradas.

| Componente | Cálculo mensual por entorno | DEV | PROD |
|---|---:|---:|---:|
| NAT Gateway | 2 × 0,045 USD/h × 730 h | 65,70 | 65,70 |
| IPv4 pública de los NAT | 2 × 0,005 USD/h × 730 h | 7,30 | 7,30 |
| Endpoints de interfaz | 3 servicios × 2 zonas × 0,01 USD/h × 730 h | 43,80 | 43,80 |
| AWS WAF | 1 ACL × 5 USD + 4 grupos × 1 USD | 9,00 | 9,00 |
| Alarmas estándar | 6 × 0,10 USD/mes | 0,60 | 0,60 |
| Llave KMS administrada por el cliente | 1 × 1 USD/mes | 1,00 | 1,00 |
| **Subtotal parcial cuantificado** | No incluye los rubros de la sección 4 | **127,40** | **127,40** |

El subtotal anterior no incluye procesamiento de datos por NAT o endpoints ni solicitudes inspeccionadas por WAF. El costo del endpoint de interfaz se cobra por zona de disponibilidad y por datos procesados; el NAT cobra por hora y por GB procesado. Las Lambdas no deben suponerse como tráfico cero del NAT sin validar el flujo de egreso y los servicios a los que se conectan.

## 4. Componentes que faltan para obtener el total mensual

| Componente desplegado | Cómo se factura / qué dato falta |
|---|---|
| RDS PostgreSQL | Horas de instancia según clase y Single-AZ/Multi-AZ; almacenamiento provisionado; I/O aplicable; monitoreo y Performance Insights. PROD tiene Multi-AZ y una clase mayor que DEV. Los respaldos pueden generar almacenamiento adicional. |
| RDS Proxy | Horas de vCPU de la instancia subyacente. La tarifa exacta de us-east-2 debe introducirse en la calculadora. El endpoint predeterminado no agrega otro cargo de PrivateLink. |
| ElastiCache Redis OSS | Horas de nodo. Hay dos nodos por entorno; PROD utiliza `cache.t4g.small` mientras DEV usa `cache.t4g.micro`. El almacenamiento de snapshots puede generar cargos. No se debe usar tarifa de Valkey: el Terraform define `engine = "redis"`. |
| AWS Backup | Almacenamiento facturable de los puntos de recuperación y cambios protegidos, con retención configurada de 14 días. Hace falta medir tamaño y variación diaria de RDS. |
| Cognito | MAU (usuarios distintos activos durante cada mes) y nivel de características. Los usuarios diarios o concurrentes no equivalen a MAU. |
| API Gateway y Lambda | Solicitudes reales, duración, memoria y llamadas por endpoint. Hay varias funciones y la mayoría de las Node.js fija al menos 512 MB aunque `lambda_memory_size` tenga 128 MB; se debe multiplicar el uso de cada función. |
| SQS, SNS y SES | Solicitudes/entregas reales y correos enviados. DEV habilita notificaciones de reservas; PROD las deshabilita en el ejemplo. El pago es simulado y no tiene tarifa de proveedor de pagos. |
| CloudFront y S3 | GB entregados, solicitudes, contenido almacenado y operaciones. El informe no aporta esos volúmenes. |
| CloudWatch | GB de logs ingeridos y conservados, métricas personalizadas y alarmas. Los grupos de logs de Lambda tienen retención configurada de 365 días. |
| Secrets Manager y KMS | Secreto administrado de RDS, posible cargo mensual por secreto y operaciones de cifrado/descifrado. La llave KMS ya aparece en el subtotal, pero no sus solicitudes. |
| Dominio y DNS | El dominio y la zona de Route 53 son preexistentes/externos al módulo de infraestructura; agregar o renovar el dominio puede implicar pagos fuera del subtotal. En el ejemplo PROD no se usa dominio personalizado. |


## 6. Lectura de la diferencia DEV/PROD

DEV y PROD tienen el mismo subtotal de red/WAF/monitoreo de esta estimación porque ambos aprovisionan la misma cantidad de NAT, direcciones públicas, endpoints, reglas WAF, alarmas y llaves KMS. La diferencia de costo total vendrá principalmente de:

- RDS: PROD usa `db.t3.small` Multi-AZ frente a `db.t3.micro` Single-AZ en DEV.
- Redis: PROD usa dos nodos `cache.t4g.small`; DEV usa dos `cache.t4g.micro`.
- Consumo y retención: PROD podría recibir más solicitudes, correos y generar más logs y respaldos, pero el informe no especifica el perfil mensual medido por entorno.
- Correo: las variables de ejemplo habilitan las notificaciones en DEV y las deshabilitan en PROD; confirmar el archivo local de PROD antes de tomar el costo como definitivo.

## 8. Fuentes y supuestos de precio

- Plantilla de estimación de costos entregada como referencia. Sus precios se reutilizan únicamente en rubros aplicables y sus totales anteriores no se trasladan a la arquitectura vigente.
- Informe *DATOS-IAC*: volúmenes de asistencia y supuestos de uso incluidos en la sección 5.
- Configuración declarativa: `iac/environments/dev/terraform.tfvars.example`, `iac/environments/prod/terraform.tfvars.example` y recursos Terraform bajo `iac/`.
- [Precios de Amazon VPC](https://aws.amazon.com/vpc/pricing/): hora y procesamiento de NAT; direcciones IPv4 públicas.
- [Precios de AWS PrivateLink](https://aws.amazon.com/privatelink/pricing/): cargos por endpoint de interfaz, zona de disponibilidad y datos procesados.
- [Precios de AWS WAF](https://aws.amazon.com/waf/pricing/): ACL, grupos/reglas y solicitudes inspeccionadas. Revisar vigencia de la tarifa al cotizar, pues AWS anunció cambios para febrero de 2027.
- [Precios de Amazon RDS](https://aws.amazon.com/rds/postgresql/pricing/) y [precios de RDS Proxy](https://aws.amazon.com/rds/proxy/pricing/): horas de base y proxy, opciones Single-AZ/Multi-AZ.
- [Precios de Amazon ElastiCache](https://aws.amazon.com/elasticache/pricing/): nodos bajo demanda y snapshots de Redis OSS.
- [AWS Billing and Cost Management](https://console.aws.amazon.com/costmanagement/): usar Cost Explorer para contrastar las proyecciones con el gasto real y filtrar por etiquetas `Project` y `Environment` cuando estén activadas.

> **Conclusión:** la arquitectura actual tiene costos fijos relevantes por mantener redundancia de red en ambos entornos y agrega cargos gestionados de base de datos, proxy, caché, seguridad, respaldo y observabilidad que no figuraban en la plantilla preliminar. El subtotal cuantificado de **127,40 USD por entorno y mes** es solo una base parcial

# EventPass — Microservicio de Órdenes

Órdenes recibe la compra del usuario, valida su JWT y guarda una orden `PENDIENTE`. La reserva de aforo y la emisión de tickets ocurren después, cuando Lambda procesa un mensaje de Amazon SQS. El cliente puede consultar el estado actualizado de la orden.

Este repositorio mantiene su propia base MySQL; no accede a las bases de Users, Eventos ni Tickets. Java 17, Spring Boot 4.1.1, Spring Data JPA y AWS SDK para Java 2.x son las tecnologías principales.

## Flujo asíncrono

1. `POST /api/v1/ordenes` valida el Bearer JWT de `COMPRADOR` y comprueba que `sub` coincida con `usuarioId`.
2. La orden y un registro de salida se guardan en **una transacción MySQL**. La respuesta es `202 Accepted`, estado `PENDIENTE`; no se espera a Eventos ni Tickets.
3. Con `SQS_ENABLED=true`, un publicador programado envía el registro a `eventpass-ordenes-pendientes` y marca la publicación. Si SQS falla, el registro permanece para reintento. Un fallo después de enviar y antes de marcar puede duplicar el mensaje; Eventos, Tickets y la actualización de estado deben tolerar reintentos por `ordenId`.
4. Lambda consulta la orden mediante una ruta interna autenticada, pide la reserva a Eventos, solicita la emisión a Tickets cuando hay cupo y actualiza Órdenes a `EMITIDA` o `RECHAZADA`.

El mensaje SQS contiene solo identificadores y cantidad; no incluye JWT ni clave de servicio:

```json
{"version":1,"tipo":"ORDEN_PENDIENTE","ordenId":901,"usuarioId":12,"eventoId":45,"cantidad":2}
```

El publicador usa una cola estándar en `us-east-1`. La configuración y el código de Lambda están documentados en el repositorio Tickets. La cola de fallos de SQS retiene mensajes que agotan los reintentos del consumidor.

## API

Base local: `http://localhost:8083`. Se conserva `/ordenes` como alias temporal de `/api/v1/ordenes` para clientes existentes.

| Método y ruta | Autenticación | Resultado |
|---|---|---|
| `POST /api/v1/ordenes` | Bearer JWT de comprador | `202 Accepted`, orden `PENDIENTE` |
| `GET /api/v1/ordenes/{ordenId}` | Bearer JWT del comprador dueño | Estado de la orden o `404` |
| `GET /api/v1/interno/ordenes/{ordenId}` | `X-EventPass-Service-Key` | Datos persistidos para que Lambda verifique el mensaje |
| `PATCH /api/v1/interno/ordenes/{ordenId}/estado` | `X-EventPass-Service-Key` | Cambia a `EMITIDA` o `RECHAZADA` de forma idempotente |

Solicitud de compra:

```http
POST /api/v1/ordenes
Authorization: Bearer <JWT del comprador>
Content-Type: application/json
```

```json
{"usuarioId":12,"eventoId":45,"cantidad":2}
```

El JWT debe estar firmado con el secreto compartido de Users, tener el emisor `eventpass-users`, rol `COMPRADOR` y `sub=12` en este ejemplo. Los identificadores y la cantidad deben ser positivos. La respuesta incluye `ordenId`, `usuarioId`, `eventoId`, `cantidad`, `estado`, `fecha`, `motivo` y `tickets`; mientras la compra está pendiente, `estado` vale `PENDIENTE` y `tickets` es `null`.

La consulta pública `GET /api/v1/ordenes/{ordenId}` requiere el JWT del comprador dueño; la consulta de Lambda utiliza la ruta interna y la clave de servicio.

Lambda consulta `GET /api/v1/interno/ordenes/{ordenId}` y compara `ordenId`, `usuarioId`, `eventoId` y `cantidad` con el mensaje antes de producir efectos. Para cerrar la compra, envía:

```http
PATCH /api/v1/interno/ordenes/901/estado
X-EventPass-Service-Key: <clave compartida>
Content-Type: application/json
```

```json
{"estado":"EMITIDA"}
```

Si no hay cupos, envía `{"estado":"RECHAZADA","motivo":"AFORO_INSUFICIENTE"}`. Una repetición del mismo estado responde `200`; un estado final distinto responde `409`. Otros estados o motivos no permitidos responden `400`. Si `INTERNAL_SERVICE_KEY` está vacía, las dos rutas internas rechazan todas las solicitudes con `401`; una clave configurada debe tener al menos 32 caracteres. La clave se mantiene fuera de Git y de SQS.

## Configuración local

Copia `.env.example` a `.env`, configura el secreto JWT compartido y, para usar Lambda, la clave interna. El archivo `.env` está excluido de Git. Variables principales:

| Variable | Uso |
|---|---|
| `SERVER_PORT` | Puerto HTTP; predeterminado `8083` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | MySQL exclusivo de Órdenes |
| `JWT_SECRET_BASE64`, `JWT_ISSUER` | Validación del JWT de Users |
| `INTERNAL_SERVICE_KEY` | Misma clave que Lambda y Tickets, mínimo 32 caracteres |
| `SQS_ENABLED` | `false` por defecto para pruebas independientes; `true` activa el publicador |
| `SQS_QUEUE_URL` | URL completa de `eventpass-ordenes-pendientes` en `us-east-1` |
| `SQS_PUBLISH_DELAY_MS` | Intervalo de publicación, predeterminado 5000 ms |

Para probar localmente sin AWS, deja `SQS_ENABLED=false`. La compra queda `PENDIENTE` en MySQL y el registro de salida se conserva hasta activar el publicador. Con SQS activo, el SDK usa las credenciales normales de AWS (perfil local o rol de EC2); ninguna credencial va en el repositorio.

El Compose local superpone aplicación y base. Usa un nombre de proyecto propio para no mezclarse con otros contenedores de desarrollo:

```powershell
docker compose -p eventpass-ordenes-ep3 -f compose.mysql.yaml -f compose.app.yaml up -d --build
docker compose -p eventpass-ordenes-ep3 -f compose.mysql.yaml -f compose.app.yaml down
```

La imagen usa compilación multi-stage con Java 17, runtime Alpine, capas Spring Boot y UID 10001. El puerto HTTP se publica solo en `127.0.0.1:8083`; MySQL, en `127.0.0.1:3307`. La aplicación corre con sistema de archivos de solo lectura, `/tmp` temporal y sin capacidades Linux. El volumen MySQL se conserva al ejecutar `down` sin `-v`. En la prueba local, MySQL llegó a `healthy`, la aplicación arrancó y `POST /api/v1/ordenes` sin JWT respondió `401`.

También puedes levantar solo MySQL con `docker compose -f compose.mysql.yaml up -d` y ejecutar la aplicación con `.\mvnw.cmd spring-boot:run` en Windows.

Las pruebas independientes usan H2 y no necesitan AWS ni los otros microservicios:

```powershell
.\mvnw.cmd test
```

Prueban que la compra y el registro de salida se guardan juntos, que las rutas internas exigen la clave, que la actualización de estado es idempotente y que un fallo SQS conserva el registro para reintento.

## Swarm y CI/CD del laboratorio

`stack.swarm.yaml` define dos réplicas de Órdenes, una MySQL con volumen `mysql-data` fijada al nodo `eventpass_db=true`, red overlay y actualizaciones con rollback. La aplicación se ejecuta sin escritura sobre la imagen y usa `/tmp` temporal. Actuator expone `/actuator/health` para el healthcheck del contenedor. MySQL no publica su puerto. El volumen local persiste al reiniciar el stack, pero no migra al worker si se pierde el manager.

En el manager se guarda `/opt/eventpass/ordenes/.env` con permisos `600`. Copia `.env.swarm.example` a `.env.swarm` **local**, completa el JWT compartido y la clave interna, y ejecuta con credenciales AWS Academy vigentes:

```powershell
python scripts/configure-manager-env.py --service ordenes
python scripts/deploy-aws-ssm.py --service ordenes --image <CUENTA>.dkr.ecr.us-east-1.amazonaws.com/eventpass-ordenes:<SHA_COMPLETO>
```

El primer script solo envía configuración al manager mediante SSM; `.env.swarm` está ignorado por Git. El segundo transfiere stack y script al manager, inicia sesión en ECR, despliega y comprueba `2/2` de aplicación y `1/1` de MySQL. Requiere la imagen ya publicada en ECR. Para la primera instalación deja `SQS_ENABLED=false`; el consumidor se habilita después de verificar los tres servicios internos. Las variables del servicio Swarm son visibles para administradores del clúster, por lo que se usan solo credenciales sencillas del laboratorio.

Los workflows `CI Órdenes` y `CD Órdenes` se activan en `develop`. CI ejecuta Maven y construye Docker sin depender de MySQL externo. CD solo despliega desde el fork `git-john-droid/Ordenes`: requiere los secretos temporales `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`, ECR en `us-east-1` y el manager activo. Provisiona ECR, publica una imagen etiquetada con el SHA y actualiza Swarm mediante SSM. `workflow_dispatch` permite ejecución manual; `CD_ENABLED=true` en las variables del fork habilita el disparo automático por push. La cuenta principal puede conservar su fork para atribución del trabajo aunque sus Actions estén bloqueadas por facturación.

El flujo SQS → Lambda → Eventos/Tickets → estado final se probó en el laboratorio también desde API Gateway. El Gateway expone la compra y consulta autenticadas, mientras las rutas internas quedan privadas; las órdenes y respuestas verificadas se detallan a continuación.

### Evidencia del laboratorio (30-11-2026)

- El fork personal `JuanCerda0/Ordenes` y el fork de Actions `git-john-droid/Ordenes` recibieron `develop`; el repositorio original `dariosalascardyn/Ordenes` no se modificó.
- ECR `eventpass-ordenes` se provisionó con etiquetas inmutables y escaneo al publicar. La imagen `71a61635ce43c7239e7e16328b01daf30e772b6e` se publicó desde [CD manual](https://github.com/git-john-droid/Ordenes/actions/runs/46370048195). Esa ejecución falló esperando que el primer arranque de MySQL terminara; el stack se recuperó después con la misma imagen.
- En Swarm: Órdenes `2/2` y MySQL `1/1`. Desde el worker, `/actuator/health` respondió `200`. Users, Tickets y Eventos conservaron también sus réplicas.
- El manager necesitó pasar de `t3.small` a `t3.medium` para ejecutar los cuatro stacks del laboratorio. Sus volúmenes quedan en el mismo disco; la IP pública cambia al detener e iniciar la instancia. El puerto `8083` está permitido solo desde el grupo de seguridad del clúster, para la comunicación privada con Lambda.
- CI aprobó las pruebas Maven, pero el primer build Docker en GitHub recibió `429` de Maven Central al descargar el wrapper. El Dockerfile ahora reintenta esa descarga y la [CI de corrección](https://github.com/git-john-droid/Ordenes/actions/runs/46414891333) terminó en éxito.
- Con `CD_ENABLED=true` en el fork de Actions, el push de `develop` lanzó [CI](https://github.com/git-john-droid/Ordenes/actions/runs/46415371024) y [CD](https://github.com/git-john-droid/Ordenes/actions/runs/46415370708) automáticamente; ambos terminaron en éxito. CD publicó la imagen `8468897eb6b99e638839642b6415d27a08fae275` y actualizó Swarm por SSM. Órdenes quedó `2/2`, MySQL `1/1` y el healthcheck privado devolvió `200` desde el worker.
- Los secretos de AWS Academy caducan al cerrar la sesión del laboratorio. Para nuevos pushes, renueva los tres secrets del fork; el `.env` del manager permanece en su disco. El manager `t3.medium` consume créditos mientras siga encendido.
- El orquestador de `Tickets-EventPass/scripts/deploy-all-aws-ssm.py` muestra un plan y, con `--apply`, reconcilia los cuatro stacks Swarm ya instalados sin unir bases ni `.env`. La prueba dejó Órdenes `2/2` distribuido entre manager y worker, MySQL `1/1` y su misma imagen ECR; las otras tres APIs también quedaron `2/2`.
- API Gateway `https://mgwgf1bfod.execute-api.us-east-1.amazonaws.com` expone `POST /api/v1/ordenes` y `GET /api/v1/ordenes/{ordenId}` por VPC Link y ALB interno. Una Lambda autorizadora exige JWT válido antes de enviar la solicitud; Órdenes también valida el JWT y la identidad del comprador. Las rutas `/api/v1/interno/ordenes/*` no tienen ruta externa y `8083` no admite CIDR públicos. Desde el Gateway, la orden `4` terminó `EMITIDA` con un ticket y la `5` `RECHAZADA` sin tickets; la compra comenzó en ambos casos como `202/PENDIENTE`.
- Para el flujo asíncrono se configuró `SQS_ENABLED=true` y la URL de `eventpass-ordenes-pendientes` en el `.env` privado del manager, y se volvió a desplegar el stack `2/2`. El worker recibió `LabInstanceProfile` para que ambas réplicas puedan publicar con el SDK sin incluir claves AWS en la imagen.
- Desde el worker, una compra creó la orden `1` como `PENDIENTE` (`202`); Lambda la terminó `EMITIDA`, reservó dos cupos del evento `1` y Tickets emitió dos tickets. Otra compra creó la orden `2` como `PENDIENTE` (`202`) y terminó `RECHAZADA` por `AFORO_INSUFICIENTE`, sin tickets. Un mensaje idéntico de la orden `1` no cambió su estado ni duplicó tickets. La prueba reproducible está en `Tickets-EventPass/infra/aws/flow_lab.py` del espacio de trabajo.
- Una prueba externa adicional creó la orden `10` mientras Eventos escalaba de `2/3` a `3/3` réplicas. Pasó de `202/PENDIENTE` a `EMITIDA` con un ticket antes de completar el escalado; tras restaurar `2/2`, la orden `11` también se emitió. El comando reproducible está en `Tickets-EventPass/infra/aws/flow_scale_lab.py`.

# Guía de ejecución de los microservicios

Guía para iniciar los servicios que existen en esta iteración. El cliente de escritorio JavaFX (`src/`) es un consumidor más de estos servicios: ver «Cliente de escritorio».

## Requisitos

- Docker y Docker Compose para levantar todo el sistema en contenedores.
- JDK 17 o superior y Maven 3.8 o superior (solo si se ejecutan los servicios o pruebas manualmente fuera de contenedores).
- Postman o `curl` para ejecutar manualmente el flujo (ver «Verificación de las pruebas»).

## Componentes y puertos

| Componente | Puerto | Base de datos / propósito |
|---|---:|---|
| `auth-service` | 8081 | `auth.db`; usuarios y emisión de tokens. |
| `banco-service` | 8082 | `banco.db`; preguntas, validación embebida y estados. |
| `revision-service` | 8083 | `revision.db`; revisión por pares y llamada REST al Banco. |
| `auditoria-service` | 8084 | `auditoria.db`; historial consumido de eventos. |
| `simulacro-service` | 8085 | `simulacro.db`; generación, resolución y calificación de simulacros (llama por REST al Banco). |
| RabbitMQ | 5672 | Broker; UI de administración en 15672. |

`docker-compose.yml` define contenedores para RabbitMQ y los cinco servicios Spring Boot (cada uno con su `Dockerfile` multi-etapa).

## Cliente de escritorio (JavaFX)

El cliente de `src/` no tiene base de datos propia para las preguntas: inicio de sesión, banco de preguntas, historial y revisión por pares se hacen por REST contra los servicios (SCRUM-68, ADR-009). Los servicios deben estar arriba antes de iniciar sesión; si alguno no responde, la ventana avisa con un mensaje y no se cae.

```bash
mvn javafx:run
```

Cada URL base se puede cambiar con una propiedad del sistema (por defecto, `localhost`):

| Propiedad | Servicio | Por defecto |
|---|---|---|
| `-Dauth.url` | `auth-service` (login y registro) | `http://localhost:8081` |
| `-Dbanco.url` | `banco-service` (preguntas, estados, estadísticas) | `http://localhost:8082` |
| `-Drevision.url` | `revision-service` (revisión por pares) | `http://localhost:8083` |
| `-Dauditoria.url` | `auditoria-service` (historial de estados) | `http://localhost:8084` |

Por ejemplo: `mvn javafx:run -Dbanco.url=http://servidor:8082`.

Límites actuales:

- La pantalla *Revisión por pares* aparece solo para `REVISOR` y `ADMINISTRADOR`; las listas de simulacros, estadísticas individuales y reportes (`simulacro-service`) aún no tienen pantalla en el cliente.
- El historial de estados lo sirve Auditoría a partir de eventos de RabbitMQ: es consistente a posteriori, así que un cambio recién hecho puede tardar un instante en aparecer.
- Las llamadas HTTP se hacen en el hilo de JavaFX con un tiempo máximo de 5 s por petición; con un servicio caído la ventana se queda esperando ese tiempo antes de mostrar el aviso.
- Verificación (2026-12-06): pruebas con servidores HTTP falsos y un flujo completo contra los cinco servicios y RabbitMQ levantados con `docker compose up --build` (crear pregunta, enviarla a revisión, que la revisión se cree sola por el evento, tomarla, dictaminar con el formato y leer el historial de Auditoría con sus cuatro registros). Las ventanas JavaFX se comprobaron bajo Xvfb contra los servicios; la interacción manual con el ratón no se ha probado.

## Ejecución en contenedores (un solo comando)

Desde la raíz del repositorio:

```bash
docker compose up -d --build
```

Este comando construye las imágenes de los cinco servicios, levanta RabbitMQ, espera su `healthcheck` e inicia `auth-service`, `banco-service`, `revision-service`, `auditoria-service` y `simulacro-service` con los puertos `8081`–`8085`, `5672` y `15672` publicados.

Comandos útiles:

```bash
docker compose ps              # estado de los contenedores
docker compose logs -f         # seguimiento de registros
docker compose down            # detiene los contenedores conservando los datos
docker compose down -v         # detiene y elimina los volúmenes de datos
```

## Ejecución local con Maven (opcional)

Si prefieres ejecutar los servicios Java directamente en tu máquina y usar solo RabbitMQ en contenedor:

1. Broker RabbitMQ:
   ```bash
   docker compose up -d rabbitmq
   ```
2. En terminales independientes:
   ```bash
   cd auth-service && mvn spring-boot:run
   cd banco-service && mvn spring-boot:run
   cd revision-service && mvn spring-boot:run
   cd auditoria-service && mvn spring-boot:run
   cd simulacro-service && mvn spring-boot:run
   ```

Revisión requiere Banco disponible cuando toma una revisión o registra un dictamen (en Compose usa `REVISION_BANCO_URL=http://banco-service:8082`; en local usa `http://localhost:8082`). Banco publica eventos al exchange `saberpro.events`; Auth publica en el mismo exchange los inicios de sesión (`auth.login-succeeded` y `auth.login-failed`), por lo que ahora también necesita RabbitMQ (si no responde, el login funciona igual pero ese intento no queda auditado). Las colas `revision.preguntas`, `auditoria.preguntas` y `auditoria.accesos` son declaradas por sus servicios consumidores. Simulacros no usa RabbitMQ: lee del Banco por REST las preguntas publicadas al generar un simulacro (en Compose usa `SIMULACRO_BANCO_URL=http://banco-service:8082`; en local usa `http://localhost:8082`). Banco, Revisión, Auditoría y Simulacros verifican localmente el token firmado por Auth, con el mismo secreto compartido.

## Verificación de las pruebas

Ejecutar en cada carpeta de servicio:

```bash
mvn -q test
```

Estado verificado el 2026-12-06: Auth 28, Banco 148, Revisión 75, Auditoría 20 y Simulacros 205 pruebas ejecutadas (476 en total); todas pasan. Son los conteos de Maven, no cobertura de líneas.

La colección de Postman vigente es `postman/saberpro-microservicios.postman_collection.json`; cubre el flujo de Auth, Banco, Revisión y Auditoría; todavía no incluye peticiones de `simulacro-service`. No hay prueba automatizada de punta a punta; el script anterior se eliminó por apuntar al diseño con `validacion-service`.

## Archivos de datos y configuración

En ejecución en contenedores, cada servicio guarda su base SQLite en `/app/data` dentro de su volumen dedicado (`auth-data`, `banco-data`, `revision-data`, `auditoria-data`, `simulacro-data`), y RabbitMQ persiste sus datos en `rabbitmq-data`. En ejecución local con Maven, cada SQLite se crea en el directorio desde el que se inicia su proceso (valores por defecto `jdbc:sqlite:*.db`). Los valores de configuración y variables de entorno admitidas pueden revisarse en:

- `auth-service/src/main/resources/application.properties` (`AUTH_DB_URL`, `AUTH_TOKEN_SECRET`)
- `banco-service/src/main/resources/application.properties` (`BANCO_DB_URL`, `BANCO_SAMPLE_DATA_ENABLED`, `BANCO_OUTBOX_RETRY_MS`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `revision-service/src/main/resources/application.properties` (`REVISION_DB_URL`, `REVISION_BANCO_URL`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `auditoria-service/src/main/resources/application.properties` (`AUDITORIA_DB_URL`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `simulacro-service/src/main/resources/application.properties` (`SIMULACRO_DB_URL`, `SIMULACRO_BANCO_URL`, `SIMULACRO_TIME_LIMIT_MINUTES`, `SIMULACRO_MIN_ANSWERED`, `AUTH_TOKEN_SECRET`)

`AUTH_TOKEN_SECRET` (y `RABBITMQ_PASSWORD` donde hay broker) no tienen valor por defecto y son obligatorios: sin ellos el servicio no arranca y `docker compose` se detiene con un mensaje. Con Compose se definen en un `.env` copiado de `.env.example` (Git lo ignora); con Maven, exportándolas en la terminal (ver «Variables de entorno» en el README de la raíz). Para un entorno no local, el equipo debe acordar la gestión y rotación del secreto; esta guía no describe un despliegue productivo.

## Limitaciones

- No se encontró configuración de escalado horizontal, balanceador ni prueba de carga.
- SQLite con una conexión compartida y métodos `synchronized` limita concurrencia y no sustenta evidencia de varias instancias compartiendo archivo.
- Los listeners de Revisión y Auditoría tienen reintentos locales de hasta 3 intentos, sin cola DLQ declarada. Al agotarse, el mensaje no se reencola indefinidamente (`*.properties`).
- Si RabbitMQ falla cuando Banco publica, el cambio de negocio persiste y el evento se guarda en `pending_events` para reenviarse en orden cuando el broker responda (ADR-021). Hay una ventana estrecha de pérdida si el proceso cae justo entre guardar el cambio y guardar el evento; los eventos de login de Auth no tienen reenvío.
- No existe prueba automatizada de punta a punta; la verificación del flujo completo es manual con la colección de Postman.

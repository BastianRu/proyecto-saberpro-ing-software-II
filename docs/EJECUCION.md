# Guía de ejecución de los microservicios

Guía para iniciar los servicios que existen en esta iteración. El cliente de escritorio JavaFX (`src/`) es un consumidor más de estos servicios: ver «Cliente de escritorio».

## Requisitos

- Docker y Docker Compose para levantar todo el sistema en contenedores.
- JDK 17 o superior y Maven 3.8 o superior (solo si se ejecutan los servicios o pruebas manualmente fuera de contenedores).
- Postman o `curl` para ejecutar manualmente el flujo (ver «Verificación de las pruebas»).

## Componentes y puertos

| Componente | Puerto | Base de datos / propósito |
|---|---:|---|
| `gateway-service` | 8080 | API Gateway (ADR-024): única entrada del cliente; valida el JWT de Keycloak y lo cambia por el token interno. |
| `auth-service` | 8081 | `auth.db`; directorio de usuarios y aprovisionamiento en Keycloak. |
| `banco-service` | 8082 | `banco.db`; preguntas, validación embebida y estados. |
| `revision-service` | 8083 | `revision.db`; revisión por pares y llamada REST al Banco. |
| `auditoria-service` | 8084 | `auditoria.db`; historial consumido de eventos. |
| `simulacro-service` | 8085 | `simulacro.db`; generación, resolución y calificación de simulacros (llama por REST al Banco). |
| Keycloak | 8086 | Proveedor de identidad (ADR-023); consola en `http://localhost:8086`. |
| RabbitMQ | 5672 | Broker; UI de administración en 15672. |

`docker-compose.yml` define contenedores para RabbitMQ, Keycloak, el API Gateway y los cinco servicios Spring Boot (cada uno con su `Dockerfile` multi-etapa). El cliente usa solo el puerto 8080; los puertos 8081–8085 quedan publicados para depuración directa y deben cerrarse en un despliegue real.

## Cliente de escritorio (JavaFX)

El cliente de `src/` no tiene base de datos propia para las preguntas: inicio de sesión, banco de preguntas, historial y revisión por pares se hacen por REST contra los servicios (SCRUM-68, ADR-009). Los servicios deben estar arriba antes de iniciar sesión; si alguno no responde, la ventana avisa con un mensaje y no se cae.

```bash
mvn javafx:run
```

Cada URL base se puede cambiar con una propiedad del sistema. Todas apuntan por defecto al API Gateway (`http://localhost:8080`); cambiarlas solo tiene sentido para apuntar a otro gateway.

| Propiedad | Servicio | Por defecto |
|---|---|---|
| `-Dauth.url` | registro y directorio de usuarios | `http://localhost:8080` |
| `-Dbanco.url` | preguntas, estados, estadísticas | `http://localhost:8080` |
| `-Drevision.url` | revisión por pares | `http://localhost:8080` |
| `-Dauditoria.url` | historial de estados | `http://localhost:8080` |
| `-Dsimulacro.url` | simulacros, estadísticas y reportes | `http://localhost:8080` |

Por ejemplo: `mvn javafx:run -Dbanco.url=http://servidor:8080`.

El login es OIDC contra Keycloak a través del gateway (`/sso/realms/saberpro/protocol/openid-connect/token`); el token resultante es un JWT que el gateway canjea por el token interno que verifican los servicios.

Límites actuales:

- La pantalla *Revisión por pares* aparece solo para `REVISOR` y `ADMINISTRADOR`; las pantallas de simulacros, estadísticas individuales y reportes (`simulacro-service`) aparecen solo para los roles correspondientes (`ESTUDIANTE` para simulacros y estadísticas; `DOCENTE`/`ADMINISTRADOR` para reportes).
- El historial de estados lo sirve Auditoría a partir de eventos de RabbitMQ: es consistente a posteriori, así que un cambio recién hecho puede tardar un instante en aparecer.
- Las llamadas HTTP se hacen en el hilo de JavaFX con un tiempo máximo de 5 s por petición; con un servicio caído la ventana se queda esperando ese tiempo antes de mostrar el aviso.
- Verificación (2026-12-06): pruebas con servidores HTTP falsos y un flujo completo contra los cinco servicios y RabbitMQ levantados con `docker compose up --build` (crear pregunta, enviarla a revisión, que la revisión se cree sola por el evento, tomarla, dictaminar con el formato y leer el historial de Auditoría con sus cuatro registros). Las ventanas JavaFX se comprobaron bajo Xvfb contra los servicios; la interacción manual con el ratón no se ha probado.

## Ejecución en contenedores (un solo comando)

Desde la raíz del repositorio:

```bash
cp .env.example .env   # y complete los valores (ver «Variables de entorno»)
docker compose up -d --build
```

Este comando construye las imágenes de los seis servicios Java, levanta RabbitMQ y Keycloak, importa el realm `saberpro` y deja el sistema accesible por el API Gateway en `http://localhost:8080`. Keycloak publica su consola en `http://localhost:8086`; los servicios siguen exponiendo `8081`–`8085` para depuración.

Usuarios de demostración del realm (contraseña `Clave123!`): `admin` (ADMINISTRADOR), `autor` (AUTOR_PREGUNTAS), `revisor` (REVISOR), `docente` (DOCENTE) y `estudiante` (ESTUDIANTE). Los usuarios registrados desde la aplicación se crean en Keycloak con el rol elegido.

Comandos útiles:

```bash
docker compose ps              # estado de los contenedores
docker compose logs -f         # seguimiento de registros
docker compose down            # detiene los contenedores conservando los datos
docker compose down -v         # detiene y elimina los volúmenes de datos
```

Si cambia `KEYCLOAK_ISSUER`, reinicie el gateway: el emisor del JWT debe coincidir exactamente con el configurado.

## Ejecución local con Maven (opcional)

Si prefieres ejecutar los servicios Java directamente en tu máquina y usar solo RabbitMQ y Keycloak en contenedor:

1. Broker e identidad:
   ```bash
   docker compose up -d rabbitmq keycloak
   ```
2. En terminales independientes:
   ```bash
   cd auth-service && mvn spring-boot:run
   cd banco-service && mvn spring-boot:run
   cd revision-service && mvn spring-boot:run
   cd auditoria-service && mvn spring-boot:run
   cd simulacro-service && mvn spring-boot:run
   cd gateway-service && mvn spring-boot:run
   ```

Para que el login funcione en local, `auth-service` necesita `KEYCLOAK_URL=http://localhost:8086`, `KEYCLOAK_AUTH_CLIENT_SECRET` y el realm ya importado; el gateway necesita `AUTH_TOKEN_SECRET`, `GATEWAY_KEYCLOAK_ISSUER=http://localhost:8086/realms/saberpro`, `GATEWAY_KEYCLOAK_JWKS_URI=http://localhost:8086/realms/saberpro/protocol/openid-connect/certs` y `GATEWAY_*_URL` con `localhost` en lugar de los nombres de contenedor. Si no se levanta Keycloak, los servicios siguen respondiendo pero el cliente no puede iniciar sesión (el gateway rechaza todo con 401).

Revisión requiere Banco disponible cuando toma una revisión o registra un dictamen (en Compose usa `REVISION_BANCO_URL=http://banco-service:8082`; en local usa `http://localhost:8082`). Banco publica eventos al exchange `saberpro.events`; Auth publica en el mismo exchange los inicios de sesión (`auth.login-succeeded` y `auth.login-failed`), por lo que ahora también necesita RabbitMQ (si no responde, el login funciona igual pero ese intento no queda auditado). Las colas `revision.preguntas`, `auditoria.preguntas` y `auditoria.accesos` son declaradas por sus servicios consumidores. Simulacros no usa RabbitMQ: lee del Banco por REST las preguntas publicadas al generar un simulacro (en Compose usa `SIMULACRO_BANCO_URL=http://banco-service:8082`; en local usa `http://localhost:8082`). Banco, Revisión, Auditoría y Simulacros verifican localmente el token interno firmado por el gateway, con el mismo secreto compartido; un JWT de Keycloak presentado directamente a un servicio se rechaza. `auth-service` publica en el mismo exchange los inicios de sesión (`auth.login-succeeded` y `auth.login-failed`) del endpoint `/login` heredado.

## Verificación de las pruebas

Ejecutar en cada carpeta de servicio:

```bash
mvn -q test
```

Estado verificado el 2026-12-06: Auth 30, Banco 148, Revisión 119, Auditoría 20, Simulacros 205, Gateway 10 y cliente JavaFX 157 pruebas ejecutadas (689 en total); todas pasan. Son los conteos de Maven, no cobertura de líneas.

La colección de Postman vigente es `postman/saberpro-microservicios.postman_collection.json`; cubre el flujo de Auth, Banco, Revisión y Auditoría; todavía no incluye peticiones de `simulacro-service`. No hay prueba automatizada de punta a punta; el script anterior se eliminó por apuntar al diseño con `validacion-service`.

## Archivos de datos y configuración

En ejecución en contenedores, cada servicio guarda su base SQLite en `/app/data` dentro de su volumen dedicado (`auth-data`, `banco-data`, `revision-data`, `auditoria-data`, `simulacro-data`); RabbitMQ persiste en `rabbitmq-data` y Keycloak en `keycloak-data`. En ejecución local con Maven, cada SQLite se crea en el directorio desde el que se inicia su proceso (valores por defecto `jdbc:sqlite:*.db`). Los valores de configuración y variables de entorno admitidas pueden revisarse en:

- `auth-service/src/main/resources/application.properties` (`AUTH_DB_URL`, `AUTH_TOKEN_SECRET`, `KEYCLOAK_URL`, `KEYCLOAK_REALM`, `KEYCLOAK_AUTH_CLIENT_ID`, `KEYCLOAK_AUTH_CLIENT_SECRET`)
- `gateway-service/src/main/resources/application.yml` (`AUTH_TOKEN_SECRET`, `KEYCLOAK_ISSUER`, `GATEWAY_KEYCLOAK_*`, `GATEWAY_*_URL`, `GATEWAY_TOKEN_TTL_MINUTES`)
- `banco-service/src/main/resources/application.properties` (`BANCO_DB_URL`, `BANCO_SAMPLE_DATA_ENABLED`, `BANCO_OUTBOX_RETRY_MS`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `revision-service/src/main/resources/application.properties` (`REVISION_DB_URL`, `REVISION_BANCO_URL`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `auditoria-service/src/main/resources/application.properties` (`AUDITORIA_DB_URL`, `AUTH_TOKEN_SECRET`, `RABBITMQ_*`)
- `simulacro-service/src/main/resources/application.properties` (`SIMULACRO_DB_URL`, `SIMULACRO_BANCO_URL`, `SIMULACRO_TIME_LIMIT_MINUTES`, `SIMULACRO_MIN_ANSWERED`, `AUTH_TOKEN_SECRET`)

`AUTH_TOKEN_SECRET` (y `RABBITMQ_PASSWORD`, `KEYCLOAK_ADMIN_PASSWORD`, `KEYCLOAK_AUTH_CLIENT_SECRET` donde aplica) no tienen valor por defecto y son obligatorios: sin ellos el servicio no arranca y `docker compose` se detiene con un mensaje. Con Compose se definen en un `.env` copiado de `.env.example` (Git lo ignora); con Maven, exportándolas en la terminal (ver «Variables de entorno» en el README de la raíz). Para un entorno no local, el equipo debe acordar la gestión y rotación del secreto; esta guía no describe un despliegue productivo.

## Limitaciones

- El API Gateway y Keycloak son puntos únicos de fallo: no tienen réplicas ni prueba de carga.
- SQLite con una conexión compartida y métodos `synchronized` limita concurrencia y no sustenta evidencia de varias instancias compartiendo archivo.
- Un usuario deshabilitado en Keycloak conserva el acceso hasta que vencen su JWT (5 minutos) y el token interno del gateway (10 minutos); no hay revocación inmediata. Una baja o un cambio de contraseña hechos solo en la consola de Keycloak dejan `auth.db` desactualizado.
- El endpoint `/login` de `auth-service` sigue emitiendo el token interno con la contraseña guardada en `auth.db`; el cliente ya no lo usa. Debe retirarse antes de un despliegue real, igual que la publicación de los puertos 8081–8085.
- Los listeners de Revisión y Auditoría tienen reintentos locales de hasta 3 intentos, sin cola DLQ declarada. Al agotarse, el mensaje no se reencola indefinidamente (`*.properties`).
- Si RabbitMQ falla cuando Banco publica, el cambio de negocio persiste y el evento se guarda en `pending_events` para reenviarse en orden cuando el broker responda (ADR-021). Hay una ventana estrecha de pérdida si el proceso cae justo entre guardar el cambio y guardar el evento; los eventos de login de Auth no tienen reenvío.
- No existe prueba automatizada de punta a punta: la verificación del flujo completo es manual (Postman y `curl` contra el gateway).

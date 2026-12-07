# ADR-023: Keycloak como proveedor de identidad (OIDC)

- **Estado:** Aceptada
- **Fecha:** 2026-12-06

## Contexto

El enunciado de la tercera iteración pide refactorizar la solución para que use «los patrones disponibles a través de Keycloak». Hasta la iteración 2 la autenticación era propia: `auth-service` guardaba usuarios en SQLite, verificaba la contraseña con Argon2 y emitía un token HMAC compartido (ADR-003). Ese esquema no ofrece inicio de sesión único, ni tokens estándar, ni revocación centralizada, y no cubre el requisito.

## Decisión

- **Keycloak es el proveedor de identidad.** Corre en Docker (`quay.io/keycloak/keycloak:26.0`, consola en `http://localhost:8086`) con un realm versionado, `keycloak/realm-saberpro.json`, que declara:
  - los cinco roles de la aplicación como roles de realm (`ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR`, `DOCENTE`, `ESTUDIANTE`);
  - los clientes OIDC `saberpro-cli` (público, concesión de contraseña para el cliente de escritorio) y `auth-service` (confidencial, cuenta de servicio con `view-realm` y `manage-users` para aprovisionar usuarios);
  - cinco usuarios de demostración, uno por rol.
- **El login del cliente es OIDC contra Keycloak.** El cliente JavaFX pide el token al endpoint `/realms/saberpro/protocol/openid-connect/token` a través del gateway (`/sso/...`, ADR-024) y usa el `access_token` (JWT firmado con RS256) como `Bearer`. El rol se lee de `realm_access.roles`.
- **`auth-service` sigue siendo el directorio de usuarios de la aplicación.** Al registrarse un usuario (`POST /usuarios`), `auth-service` lo crea o actualiza en Keycloak con la API de administración (contraseña y rol incluidos) **antes** de guardarlo en `auth.db`; si Keycloak falla, el registro responde `503` y no deja un usuario que no pueda iniciar sesión. Si `KEYCLOAK_URL` está vacío (pruebas y ejecución local con Maven), el aprovisionamiento no se hace.
- **El token HMAC no desaparece: queda como contrato interno.** El gateway valida el JWT de Keycloak y emite el token HMAC de ADR-003 hacia los servicios, que no cambian. Así el requisito se cumple sin reescribir los cinco filtros ni sus pruebas.
- **El secreto del cliente de aprovisionamiento no vive en el repositorio.** El realm lo trae como marcador `__AUTH_CLIENT_SECRET__` y el contenedor lo sustituye desde `KEYCLOAK_AUTH_CLIENT_SECRET` al arrancar (ADR-018).

## Alternativas consideradas

- **Migrar los cinco servicios a validar el JWT directamente (JWKS):** es el camino «puro», pero obliga a reescribir los filtros y decenas de pruebas con tokens firmados, con alto riesgo para la entrega. Queda como evolución si se retira el token interno.
- **Seguir con autenticación propia y documentar Keycloak como pendiente:** no cumple un requisito explícito del enunciado.
- **Autorización por código + PKCE en el cliente de escritorio:** más seguro frente a robo de credenciales, pero exige abrir un navegador y registrar una URI de redirección; para una aplicación de escritorio de curso, la concesión de contraseña es suficiente y está acotada al cliente público.
- **Federar usuarios con el SQLite de `auth-service` mediante un SPI de Keycloak:** más código y acoplamiento que aprovisionar por API.

## Consecuencias

- Levantar el sistema exige `KEYCLOAK_ADMIN_PASSWORD` y `KEYCLOAK_AUTH_CLIENT_SECRET` (además de los secretos de ADR-018); el resto de valores del realm son de demostración.
- Deshabilitar un usuario en Keycloak corta el acceso cuando vence su JWT (5 minutos por defecto) o el token interno emitido por el gateway (10 minutos); no es revocación inmediata.
- Los usuarios existen en dos lugares (Keycloak y `auth.db`); el alta los mantiene sincronizados, pero una baja o un cambio de contraseña hecho solo en la consola de Keycloak deja `auth.db` desactualizado. Ver `docs/PENDIENTES.md`.
- La consola de Keycloak se publica en el puerto 8086 para administración; en un despliegue real debe ir detrás de TLS y no exponerse públicamente.

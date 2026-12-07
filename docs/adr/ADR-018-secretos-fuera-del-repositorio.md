# ADR-018: Secretos fuera del repositorio

- **Estado:** Aceptada
- **Fecha:** 2026-12-06 (historial Git: `95f5520`)

## Contexto

Los servicios comparten un secreto para firmar (`auth-service`) y verificar (banco, revisión, auditoría y simulacros) el token, y el broker RabbitMQ tiene credenciales. En la iteración 2 el secreto se leía de `AUTH_TOKEN_SECRET`, pero con un **valor por defecto de desarrollo escrito** en cada `application.properties`, en `docker-compose.yml` y en los README, y la contraseña del broker era `guest` por defecto. SCRUM-63 pide que ningún secreto aparezca en el repositorio y que los valores se entreguen por configuración del entorno.

El riesgo de un valor por defecto no es el desarrollo local sino el olvido: quien despliegue sin definir la variable levantaría servicios que firman y aceptan tokens con un secreto que cualquiera puede leer en el repositorio, y podría fabricarse un token de `ADMINISTRADOR`.

## Decisión

- **Sin valor por defecto.** `auth.token.secret=${AUTH_TOKEN_SECRET}` en los cinco servicios: si la variable no está, Spring no resuelve el marcador y el servicio **no arranca** (falla rápido y de forma visible, en vez de funcionar de forma insegura). `spring.rabbitmq.password=${RABBITMQ_PASSWORD:}` queda vacío por defecto.
- **Compose exige los valores.** `${AUTH_TOKEN_SECRET:?mensaje}` y `${RABBITMQ_PASSWORD:?mensaje}`: sin ellos `docker compose` se detiene diciendo qué falta. Los lee de un `.env` local.
- **`.env.example` versionado, `.env` ignorado.** El ejemplo solo trae los nombres, sin valores; el README explica cómo generar un secreto (`openssl rand -hex 32`) y cómo exportarlo para ejecutar con Maven.
- **El usuario `guest` se conserva** como valor por defecto del usuario: es el de fábrica de RabbitMQ y no es secreto. Lo que se retira es la contraseña.
- **Las pruebas definen su propio secreto** (`@SpringBootTest(properties = …)`), de modo que `mvn test` no necesita nada del entorno.
- **Un verificador repetible**, `scripts/verificar-secretos.sh`, falla si un archivo versionado vuelve a tener un valor por defecto de secreto o un archivo de claves.

## Ampliación de la iteración 3 (ADR-023)

Keycloak agrega dos secretos más, con el mismo criterio: `KEYCLOAK_AUTH_CLIENT_SECRET` (cliente de aprovisionamiento) y `KEYCLOAK_ADMIN_PASSWORD` (consola). El realm versionado trae el marcador `__AUTH_CLIENT_SECRET__` y el contenedor lo sustituye desde el entorno al arrancar; Compose exige ambas variables con `${...:?mensaje}`. `scripts/verificar-secretos.sh` sigue comprobando que no se cuele un valor real en archivos versionados.

## Alternativas consideradas

- **Mantener el valor por defecto de desarrollo:** más cómodo, pero es justo el riesgo descrito; la comodidad se recupera con `.env.example` y un comando para generar el secreto.
- **Gestor de secretos (Docker secrets, Vault):** es lo correcto para producción, pero excede el alcance de un curso y de un despliegue local; queda como mejora si el sistema se despliega de verdad.
- **Reescribir el historial de Git para borrar el valor antiguo:** innecesario, porque era un valor de desarrollo y no un secreto real, y reescribir ramas compartidas tiene un costo mayor que el beneficio. Si el valor antiguo se usó alguna vez en un entorno real, debe rotarse.

## Consecuencias

- Quien ejecute el sistema por primera vez debe definir `AUTH_TOKEN_SECRET` (y `RABBITMQ_PASSWORD` con Compose) antes de arrancar. Está documentado en el README de la raíz y en `docs/EJECUCION.md`.
- Todos los servicios deben recibir el mismo secreto; si no coincide, los tokens se rechazan con 401.
- Las colecciones de Postman conservan contraseñas de usuarios de ejemplo (`Clave123!`) para crear usuarios de demostración; no son credenciales del sistema.
- El valor del secreto sigue viviendo en el entorno y en el `.env` de cada máquina; su rotación y custodia en un despliegue real siguen pendientes (ver `docs/PENDIENTES.md`).

# Keycloak: proveedor de identidad (ADR-023)

`realm-saberpro.json` es el realm que Keycloak importa al arrancar el contenedor.
Declara:

- los cinco roles de la aplicación como roles de realm: `ADMINISTRADOR`,
  `AUTOR_PREGUNTAS`, `REVISOR`, `DOCENTE` y `ESTUDIANTE`;
- el cliente público `saberpro-cli`, con concesión de contraseña, que usa el
  cliente de escritorio;
- el cliente confidencial `auth-service`, con cuenta de servicio y los roles
  `view-realm` y `manage-users`, con el que `auth-service` aprovisiona usuarios;
- cinco usuarios de demostración (`admin`, `autor`, `revisor`, `docente` y
  `estudiante`), todos con contraseña `Clave123!`.

El secreto del cliente `auth-service` **no está en el repositorio**: el archivo
trae el marcador `__AUTH_CLIENT_SECRET__` y el contenedor lo sustituye desde
`KEYCLOAK_AUTH_CLIENT_SECRET` al arrancar (`docker-compose.yml`).

La consola queda en `http://localhost:8086` (credenciales de
`KEYCLOAK_ADMIN` y `KEYCLOAK_ADMIN_PASSWORD`). El login del cliente entra por el
gateway en `http://localhost:8080/sso/realms/saberpro/protocol/openid-connect/token`.

Si se cambia el realm o el secreto del cliente, hay que borrar el volumen
`keycloak-data` (por ejemplo, `docker compose rm -sf keycloak && docker volume rm
proyecto-saberpro-ing-software-ii_keycloak-data`) para que la importación se repita:
Keycloak no reimporta un realm que ya existe.

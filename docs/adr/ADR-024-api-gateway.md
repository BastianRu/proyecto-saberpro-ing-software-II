# ADR-024: API Gateway con Spring Cloud Gateway

- **Estado:** Aceptada
- **Fecha:** 2026-12-06

## Contexto

El enunciado pide una arquitectura de microservicios «incluyendo una API Gateway». Hoy el cliente de escritorio conoce cinco direcciones y cinco puertos, cada servicio publica su puerto y no hay un punto único de entrada ni de control. Además, con Keycloak (ADR-023) alguien tiene que validar el JWT antes de que la petición llegue a los servicios.

## Decisión

- **Un módulo nuevo, `gateway-service` (puerto 8080),** sobre Spring Boot 3.3.5 y Spring Cloud Gateway 2023.0.3. Enruta por prefijo de ruta:
  - `/sso/**` → Keycloak (login OIDC), sin validación propia;
  - `/login` y `/usuarios` → `auth-service` (públicos, como hasta ahora);
  - `/preguntas/**` y `/estadisticas` → `banco-service`;
  - `/revisiones/**` → `revision-service`;
  - `/auditoria/**` → `auditoria-service`;
  - `/simulacros/**`, `/estadisticas/mias/**` y `/reportes/**` → `simulacro-service`.
- **Intercambio de token en el borde.** Un `GlobalFilter` exige `Authorization: Bearer <JWT>`, verifica la firma RS256 contra el JWKS del realm, el emisor y el vencimiento, toma `preferred_username` y el rol de `realm_access.roles`, y reescribe la cabecera con el token HMAC interno (ADR-003) antes de reenviar. Sin JWT válido responde `401` con el mismo cuerpo de error que los servicios. Los servicios no cambian.
- **El cliente JavaFX apunta solo al gateway** (`http://localhost:8080` por defecto); ya no conoce los puertos de los servicios.
- **Sin dependencia JWT adicional:** la verificación usa `java.security` + Jackson, y las claves del realm se cachean 5 minutos con refresco por `kid`.

## Alternativas consideradas

- **Nginx o Traefik como gateway:** resolvería el enrutamiento, pero la validación del JWT y el intercambio de token habría que hacerlos igual con configuración y Lua/plugins; Spring Cloud Gateway comparte lenguaje y pruebas con el resto.
- **Gateway sin intercambio (reenviar el JWT y que cada servicio lo valide):** obliga a tocar los cinco servicios y sus pruebas (ver ADR-023).
- **Mantener el acceso directo a los puertos publicados:** se conserva para depuración local, pero el cliente y la documentación usan el gateway; los servicios confían en el token interno, no en el JWT.
- **Kong o Apigee:** más completos, pero otra infraestructura que aprender y operar para el curso.

## Consecuencias

- El gateway es un punto único de fallo y un salto adicional de red; para el alcance del curso se acepta. Al no tener réplicas, una caída del gateway deja sin acceso a la aplicación.
- El gateway necesita `AUTH_TOKEN_SECRET` (para firmar el token interno) y la URL del JWKS; si Keycloak no responde, las peticiones con JWT se rechazan con `401`.
- `POST /usuarios` y `GET /usuarios` siguen siendo públicos a través del gateway, igual que antes: el registro ocurre antes del login y el directorio de revisores se consulta desde el cliente. Endurecerlo queda como pendiente.
- Las rutas publicadas por el gateway son las únicas que el cliente usa; los puertos 8081–8085 siguen expuestos en Compose para depuración y deben cerrarse en un despliegue real.

# gateway-service

API Gateway del Banco de Preguntas (ADR-024). Es la única entrada del cliente de
escritorio: enruta hacia los cinco servicios y canjea el JWT de Keycloak por el
token interno firmado que los servicios ya verifican.

## Rutas

| Prefijo | Destino |
|---|---|
| `/sso/**` | Keycloak (login OIDC); al destino se le quita `/sso` |
| `/login`, `/usuarios` | `auth-service` (públicos) |
| `/preguntas/**`, `/estadisticas` | `banco-service` |
| `/revisiones/**` | `revision-service` |
| `/auditoria/**` | `auditoria-service` |
| `/simulacros/**`, `/estadisticas/mias/**`, `/reportes/**` | `simulacro-service` |

Toda ruta que no sea pública exige `Authorization: Bearer <JWT>`; el filtro
verifica firma RS256 contra el JWKS del realm, emisor y vencimiento, toma el
login y el rol de `realm_access.roles`, y reescribe la cabecera con el token
interno (`login|ROL|vencimiento` + HMAC-SHA256, ADR-003). Sin JWT válido responde
401 con el mismo cuerpo de error que los servicios.

## Ejecutar

```bash
mvn spring-boot:run     # http://localhost:8080 (por defecto)
```

| Propiedad | Variable | Uso |
|---|---|---|
| `server.port` | `SERVER_PORT` | Puerto del gateway (8080). |
| `gateway.keycloak.issuer` | `GATEWAY_KEYCLOAK_ISSUER` / `KEYCLOAK_ISSUER` | Emisor esperado en el JWT. Debe coincidir con el de Keycloak. |
| `gateway.keycloak.jwks-uri` | `GATEWAY_KEYCLOAK_JWKS_URI` | JWKS del realm (URL interna del contenedor). |
| `gateway.token.secret` | `AUTH_TOKEN_SECRET` | Mismo secreto que verifican los servicios. Obligatorio. |
| `gateway.token.ttl-minutes` | `GATEWAY_TOKEN_TTL_MINUTES` | Vigencia del token interno (10 minutos). |
| `gateway.*-url` | `GATEWAY_*_URL` | URL de cada servicio; en Compose son nombres de contenedor. |

## Pruebas

```bash
mvn test    # 10 pruebas: emisión del token interno, verificación del JWT y filtro de intercambio
```

Las pruebas no levantan Keycloak: sirven un JWKS falso por HTTP y firman los JWT
con una clave RSA generada en el momento.

## Docker

`Dockerfile` multi-etapa (Maven + JRE 17). Compose lo publica en `8080` y espera
a Keycloak y a los cinco servicios.

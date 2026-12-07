# auth-service

Microservicio de **Usuarios y Autenticacion** (HU01) del proyecto *Banco de
Preguntas Saber Pro* (Ingenieria de Software II, Universidad del Cauca).

Registra usuarios con contrasenas cifradas, valida credenciales y emite tokens
firmados que los demas servicios verifican localmente. Es el dueno de su propia
base de datos SQLite (`auth.db`); no consulta a los otros servicios.

## Responsabilidades del servicio

1. **Registro de usuarios:** login unico, nombre completo, rol y contrasena.
2. **Politica de contrasenas:** minimo 6 caracteres, al menos un digito, una
   mayuscula y un caracter especial.
3. **Cifrado:** la contrasena se guarda con Argon2id; nunca en texto plano ni en
   las respuestas HTTP.
4. **Inicio de sesion:** verifica las credenciales y devuelve un token firmado
   con HMAC-SHA256.
5. **Listado de usuarios:** consulta de los usuarios registrados, sin exponer el
   hash de la contrasena.

**Roles admitidos:** `ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR`, `DOCENTE` y
`ESTUDIANTE`.

## Requisitos

- JDK 17 o superior.
- Maven 3.8 o superior.
- Conexion a internet la primera vez, para descargar las dependencias de Spring
  Boot, SQLite y Argon2.

## Compilar y probar

Desde la carpeta `auth-service`:

```bash
mvn test
```

Ejecuta 30 pruebas: contrato REST con `MockMvc` (6), emision y verificacion del
token (7) y logica de usuarios, incluido el aprovisionamiento en Keycloak (17). Entre ellas hay una prueba de contrato con
un vector fijo del token, compartida con `banco-service`, para detectar cambios
incompatibles en el formato.

## Ejecutar

```bash
mvn spring-boot:run
```

El servicio queda escuchando en `http://localhost:8081` y crea (o reutiliza)
`auth.db` en el directorio desde el que se ejecuta.

Variables de configuracion en `src/main/resources/application.properties`:

| Propiedad | Valor por defecto | Uso |
|---|---|---|
| `server.port` | `8081` | Puerto HTTP. |
| `auth.db.url` | `jdbc:sqlite:auth.db` | Base de datos propia del servicio. |
| `auth.token.secret` | sin valor por defecto (`AUTH_TOKEN_SECRET`, obligatorio) | Secreto compartido con los demás servicios; debe tener al menos 16 caracteres. Si falta, el servicio no arranca. |
| `auth.token.ttl-minutes` | `60` | Vigencia del token en minutos. |
| `auth.keycloak.url` | vacio (`KEYCLOAK_URL`) | Si esta vacio, el registro solo guarda en `auth.db` (pruebas y Maven local). |
| `auth.keycloak.realm` | `saberpro` | Realm de Keycloak donde se aprovisionan los usuarios. |
| `auth.keycloak.client-id` | `auth-service` | Cliente confidencial con permisos de administracion de usuarios. |
| `auth.keycloak.client-secret` | sin valor por defecto (`KEYCLOAK_AUTH_CLIENT_SECRET`, obligatorio si hay URL) | Secreto del cliente de aprovisionamiento. |

> Defina `AUTH_TOKEN_SECRET` en el entorno (ver el README de la raíz, «Variables de entorno») y use
> el mismo valor en `auth-service`, el gateway y los demás servicios.

Con Keycloak configurado (ADR-023), `POST /usuarios` crea o actualiza al usuario
en Keycloak —perfil, contraseña y rol— **antes** de guardarlo en `auth.db`; si
Keycloak falla responde 503 y no deja una cuenta que no pueda iniciar sesión.
El login normal del cliente es OIDC contra Keycloak a través del API Gateway
(ADR-024); `POST /login` se conserva por compatibilidad y emite el token interno.

## Contrato de la API REST

Los errores de negocio usan el cuerpo
`{"message": "...", "errors": ["..."]}`.

### 1. `POST /usuarios`

Registra un usuario activo.

```json
{
  "login": "ana",
  "fullName": "Ana Perez",
  "role": "AUTOR_PREGUNTAS",
  "password": "Clave123!"
}
```

- **Respuesta:** `201 Created` con `id`, `login`, `fullName`, `role` y `status`.
- **Errores:** `400` si la contrasena no cumple la politica, el rol no existe o
  el cuerpo esta mal formado; `409` si el login ya existe.

### 2. `POST /login`

```json
{
  "login": "ana",
  "password": "Clave123!"
}
```

- **Respuesta:** `200 OK`

```json
{
  "token": "<payload>.<firma>",
  "subject": "ana",
  "role": "AUTOR_PREGUNTAS",
  "expiresAt": "2026-11-18T22:30:00"
}
```

- **Errores:** `401` si el usuario no existe, esta inactivo o la contrasena es
  incorrecta. El mensaje es el mismo en los tres casos.
- **Auditoria:** cada intento (correcto o fallido) se publica como evento
  `auth.login-succeeded` / `auth.login-failed` en el exchange `saberpro.events`, con
  usuario, fecha y, si fallo, el motivo (`USUARIO_INEXISTENTE`, `USUARIO_INACTIVO` o
  `CONTRASENA_INCORRECTA`). Nunca incluye la contrasena. Si RabbitMQ no responde, el
  login funciona igual y solo se escribe una advertencia en el log. Un administrador
  consulta el registro en `auditoria-service` (`GET /auditoria/usuarios/{login}`).

El token se envia a los demas servicios como
`Authorization: Bearer <token>`.

### 3. `GET /usuarios`

- **Respuesta:** `200 OK` con la lista de usuarios, sin `hashedPassword`.

### Formato del token

```
base64url(subject|role|expiresAt).base64url(HMAC-SHA256(payload, secreto))
```

- `base64url` sin relleno (`=`).
- `expiresAt` es un `LocalDateTime` ISO-8601 expresado en UTC, sin zona explícita,
  por ejemplo `2026-11-04T13:00`. El emisor usa `Clock.systemUTC()` y los
  verificadores deben comparar contra UTC.
- El login no puede contener el caracter `|`.
- `banco-service` verifica la firma y la vigencia sin llamar a este servicio.

## Coleccion Postman

La coleccion `postman/auth-service.postman_collection.json` contiene registro,
inicio de sesion y listado. El login guarda el token en la variable de coleccion
`token` para reutilizarlo. Importala en Postman y ejecutala contra
`http://localhost:8081`.

## Estructura

```
auth-service/
├── pom.xml
├── README.md
├── postman/
│   └── auth-service.postman_collection.json
└── src/
    ├── main/
    │   ├── java/com/unicauca/lisw2t2g08/auth/
    │   │   ├── AuthServiceApplication.java
    │   │   ├── domain/      (User, Role, UserStatus, PasswordPolicy, AuthToken)
    │   │   ├── application/ (UserService, TokenSigner y excepciones)
    │   │   │   └── port/
    │   │   │       ├── in/  (IUserService)
    │   │   │       └── out/ (IUserRepository, IPasswordHasher)
    │   │   ├── adapter/
    │   │   │   ├── in/rest/          (AuthController, ApiExceptionHandler)
    │   │   │   └── out/
    │   │   │       ├── persistence/  (SQLiteUserRepository)
    │   │   │       └── security/     (Argon2PasswordHasher)
    │   │   └── config/      (AuthConfig - base de datos y beans)
    │   └── resources/
    │       └── application.properties
    └── test/java/com/unicauca/lisw2t2g08/auth/
        ├── adapter/in/rest/  (AuthControllerTest)
        └── application/      (TokenSignerTest, UserServiceTest, FakeUserRepository)
```

# Proyecto Banco de Preguntas Pruebas Saber Pro

> **Aviso de vigencia:** `src/` es el cliente de escritorio JavaFX. Nació como la **primera iteración** (monolito con SQLite) y desde SCRUM-68 consume los servicios por REST a través del API Gateway (8080).
> La implementación se compone de `keycloak` (8086, proveedor de identidad OIDC),
> `gateway-service` (8080, API Gateway), `auth-service` (8081),
> `banco-service` (8082), `revision-service` (8083), `auditoria-service` (8084) y
> `simulacro-service` (8085, iteración 3).
> La validación estructural se ejecuta como pipeline embebido en `banco-service`; ya
> no existe `validacion-service`. Cada servicio tiene su propio `pom.xml` y base SQLite.
> Para iniciar el broker y los servicios, consulta sus README y `docker-compose.yml`.
>
> Documentación e índice de archivos: [`docs/README.md`](docs/README.md).
> Decisiones vigentes: [`docs/decisiones-iteracion-2.md`](docs/decisiones-iteracion-2.md).
> **SAD vigente (Sprint 3):** [`entregables/sprint-3/SAD_Banco_Preguntas_Iteracion3.pdf`](entregables/sprint-3/SAD_Banco_Preguntas_Iteracion3.pdf). Su fuente está en `docs/sad/` y se regenera con `python3 scripts/generar-sad.py`. El SAD de la iteración 2 (cuatro servicios) se conserva en `entregables/historico/` y ya no describe la arquitectura vigente.

La primera iteración fue una aplicación de escritorio en Java (JavaFX + SQLite)
construida siguiendo los principios SOLID, con Inversión de Dependencias como
eje central. Hoy el cliente conserva esa estructura (MVC + Observer, dependencias
hacia interfaces) pero obtiene las preguntas, el historial y las revisiones de los
servicios (ver «Iteración 2: microservicios» y `docs/EJECUCION.md`).

## Historia de usuario implementada

**HE 1: Gestión de usuarios**

| Funcionalidad | Descripción |
|---|---|
| Registro de usuarios | Login, nombre completo, rol, estado (Activo/Inactivo) y contraseña. El login es único. |
| Inicio de sesión | Verificación de credenciales contra la contraseña cifrada almacenada. |
| Listado de usuarios | Consulta de los usuarios registrados. |
| Política de contraseña | Mínimo 6 caracteres, al menos un dígito, una mayúscula y un carácter especial. |
| Cifrado | La contraseña se guarda con Argon2id, nunca en texto plano. |

**Roles disponibles:** `ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR`, `DOCENTE`, `ESTUDIANTE`.

**Banco de preguntas: gestión del estado** (patrón Capas + micro patrón MVC + patrón Observer)

Desde el menú principal, los roles `ADMINISTRADOR`, `AUTOR_PREGUNTAS` y `REVISOR`
abren el *Banco de preguntas* (servido por `banco-service`): se selecciona una pregunta, se cargan sus datos
(Id, Nombre, Pregunta, Opciones, Respuesta correcta, Estado e historial de estados)
y se cambia su estado dentro de las transiciones válidas de la máquina de estados
(*Borrador*, *Pendiente de revisión*, *En revisión*, *Aprobada*, *Rechazada*,
*Publicada* y *Archivada*; una pregunta archivada no se puede reactivar y no hay
borrado físico). Cada cambio se registra en el historial con el usuario y la fecha,
y notifica automáticamente a dos vistas observadoras: el conteo de preguntas por
estado y una gráfica en pastel con los porcentajes.

| Rol MVC | Clase |
|---|---|
| Modelo (y sujeto observable) | `RestQuestionService` (extiende `Subject`, implementa `IQuestionService`; habla con Banco y Auditoría) |
| Vista | `QuestionManagementView`, `QuestionStatisticsView`, `QuestionChartView` |
| Controlador | `QuestionController` |

**HE 3: Validación estructural** (patrón Pipeline / Tuberías y Filtros)

Un borrador de pregunta atraviesa en `banco-service` una tubería de filtros en
orden (ADR-004); cada filtro valida una regla y, si falla, el servicio responde
422 con la lista de errores, que el cliente muestra en el editor
(`ValidationException`).

| Orden | Filtro | Requisito | Regla |
|---|---|---|---|
| 1 | `ContextFilter` | RF-08 | Toda pregunta debe tener contexto (mínimo 20 caracteres). |
| 2 | `DirectQuestionFilter` | RF-09 | Una única pregunta directa, con formato de pregunta (termina en `?`, un solo `?`). |
| 3 | `DistractorCountFilter` | RF-10 | Exactamente cuatro distractores (cinco opciones con la correcta). |
| 4 | `ForbiddenExpressionFilter` | RF-12 | Se prohíben "Todas las anteriores" y "Ninguna de las anteriores". |
| 5 | `DistractorFormatFilter` | RF-13 | Opciones no vacías, de al menos 3 caracteres, con mayúscula inicial y sin repetirse. |
| 6 | `CorrectAnswerFilter` | RF-11 | Una única respuesta correcta, con índice válido y no repetida entre las opciones. |

El cliente ya no valida por su cuenta: envía el borrador y presenta lo que el
servidor rechaza. La tubería (con un filtro adicional de campos obligatorios) y sus
pruebas están en `banco-service`.

## Arquitectura

```
src/main/java/com/unicauca/lisw2t2g08/
├── main/      MainApp (punto de entrada y composición de dependencias)
├── ui/        LoginView, RegisterView, MainMenuView (JavaFX)
│              QuestionController, QuestionManagementView, QuestionStatisticsView,
│              QuestionChartView, QuestionBankWindows, ReviewView
├── service/   IUserService, UserService y excepciones de negocio
│              IQuestionService, IReviewService, ValidationException, ServiceUnavailableException
├── access/    RestAuthClient, RestQuestionService, RestReviewClient, RestJsonClient
│              IUserRepository, SQLiteUserRepository, DatabaseConnection, Argon2PasswordHasher (heredados)
├── domain/    User, Role, UserStatus, PasswordPolicy, IPasswordHasher
│              Question, QuestionDistractors, QuestionState, QuestionStatistics
│              CurrentSession, Review, ReviewStatus, ReviewDecision, ReviewFormat, CriterionRating
└── infra/     Observer, Subject (patrón Observer)
```

Las capas superiores dependen de abstracciones (`IUserService`,
`IUserRepository`, `IPasswordHasher`, `IQuestionService`, `IReviewService`),
y las implementaciones concretas se inyectan en `MainApp`.

## Requisitos

- JDK 17 o superior
- Maven 3.8 o superior
- Entorno gráfico (la aplicación es de escritorio con JavaFX 21)
- Conexión a internet la primera vez, para descargar las dependencias (JavaFX, sqlite-jdbc, argon2-jvm)

## Cómo ejecutar

```bash
mvn clean compile
mvn javafx:run
```

Los servicios deben estar arriba (`docker compose up -d --build`, ver más abajo y
`docs/EJECUCION.md`). Las preguntas ya no se guardan en una base local; las
URL de los servicios se pueden cambiar con `-Dauth.url`, `-Dbanco.url`,
`-Drevision.url` y `-Dauditoria.url`.

## Pruebas unitarias

```bash
mvn test
```

Las del cliente (110) cubren `User`, `PasswordPolicy` y `UserService` (con
repositorio y hasher falsos), el dominio del banco de preguntas (`Question`,
`QuestionState`, `QuestionDistractors`, `QuestionStatistics`), `Subject`,
`QuestionController` (con un servicio falso) y los adaptadores REST
`RestQuestionService` y `RestReviewClient`, que se prueban contra un servidor
HTTP falso del JDK (`FakeHttpService`): rutas, encabezado `Authorization`,
traducción de errores (400, 401, 422, 403, 404, 409, 503) y notificación a los
observadores tras crear, modificar o cambiar de estado. Las reglas de
validación se prueban en `banco-service`.

`QuestionControllerMockitoTest` usa Mockito sobre `IQuestionService` (delegación
de listar, buscar, crear, modificar, consultar, cambiar estado, historial y
estadísticas).



## Iteración 2: microservicios

El dominio se reparte en cinco servicios de negocio Spring Boot (base de datos SQLite propia cada uno) que se comunican
por REST y por eventos en RabbitMQ, con Keycloak como proveedor de identidad y un API Gateway como única entrada:

| Servicio | Puerto | Responsabilidad |
|---|---|---|
| `keycloak` | 8086 | Proveedor de identidad OIDC: login, roles y JWT |
| `gateway-service` | 8080 | API Gateway: enruta y canjea el JWT por el token interno |
| `auth-service` | 8081 | Usuarios, aprovisionamiento en Keycloak y token interno |
| `banco-service` | 8082 | Preguntas, validación estructural embebida, ciclo de vida (patrón State), roles |
| `revision-service` | 8083 | Revisión por pares; ejecuta aprobar/rechazar en el Banco |
| `auditoria-service` | 8084 | Historial de preguntas a partir de los eventos del Banco |
| `simulacro-service` | 8085 | Simulacros: genera, resuelve y califica simulacros con preguntas publicadas (patrones Strategy y Builder) |

```bash
cp .env.example .env                         # complete los valores (ver «Variables de entorno»)
docker compose up -d --build                 # RabbitMQ, Keycloak, gateway y los cinco servicios
mvn javafx:run                               # cliente de escritorio; habla solo con el gateway (8080)
```

Usuarios de demostración del realm: `admin`, `autor`, `revisor`, `docente` y `estudiante`, todos con contraseña `Clave123!`.

Para ejecutar los servicios manualmente con Maven (levantando RabbitMQ y Keycloak en contenedor):

```bash
docker compose up -d rabbitmq keycloak
cd auth-service && mvn spring-boot:run       # y lo mismo en banco-, revision-, auditoria-, simulacro- y gateway-service
```

## Variables de entorno (secretos y broker)

**Los secretos no están en el repositorio.** Los servicios los leen de variables de entorno y
**no tienen valor por defecto**: sin `AUTH_TOKEN_SECRET` el servicio no arranca, y `docker compose`
se detiene con un mensaje si falta alguno. Así ningún secreto queda escrito en un archivo versionado
y nadie puede falsificar tokens con un valor que se lea en GitHub.

| Variable | Uso | Obligatoria | Por defecto |
|---|---|---|---|
| `AUTH_TOKEN_SECRET` | Firma (gateway) y verificación (banco, revisión, auditoría, simulacros) del token interno. Mínimo 16 caracteres. | Sí | — |
| `KEYCLOAK_ADMIN_PASSWORD` | Administrador de la consola de Keycloak. | Sí (contenedor de Keycloak) | — |
| `KEYCLOAK_AUTH_CLIENT_SECRET` | Secreto del cliente con el que `auth-service` aprovisiona usuarios. | Sí (Keycloak y auth) | — |
| `KEYCLOAK_ISSUER` | Emisor del JWT que valida el gateway. | No | `http://localhost:8086/realms/saberpro` |
| `RABBITMQ_PASSWORD` | Contraseña del broker. | Sí (banco, revisión, auditoría y el contenedor del broker) | — |
| `RABBITMQ_USERNAME` | Usuario del broker. `guest` es el de fábrica de RabbitMQ y no es secreto. | No | `guest` |
| `RABBITMQ_HOST` | Host del broker AMQP. | No | `localhost` |
| `RABBITMQ_PORT` | Puerto AMQP. | No | `5672` |

**Con Docker Compose:** copie `.env.example` a `.env` (Git lo ignora), complete los dos valores y ejecute `docker compose up -d --build`; Compose lee `.env` solo.

```bash
cp .env.example .env
# edite .env: AUTH_TOKEN_SECRET (p. ej. el resultado de `openssl rand -hex 32`) y RABBITMQ_PASSWORD
```

**Con Maven (sin Docker):** exporte las mismas variables en la terminal donde ejecuta cada servicio.

```bash
export AUTH_TOKEN_SECRET=$(openssl rand -hex 32)   # el MISMO valor en todas las terminales
export RABBITMQ_PASSWORD=...                       # el mismo que usó para levantar el broker
cd auth-service && mvn spring-boot:run
```

> Todos los servicios deben usar el **mismo** `AUTH_TOKEN_SECRET`; si no coincide, los tokens emitidos
> por `auth-service` se rechazan con 401. Las pruebas (`mvn test`) definen su propio secreto y no
> necesitan nada. Para comprobar que no se versionó ningún secreto: `scripts/verificar-secretos.sh`.

Cada servicio tiene su `README.md`. La colección `postman/saberpro-microservicios.postman_collection.json` recorre el flujo completo.
El detalle del diseño está en `CONTEXTO_PROYECTO.md`; las decisiones, contratos y limitaciones, en `docs/decisiones-iteracion-2.md`.

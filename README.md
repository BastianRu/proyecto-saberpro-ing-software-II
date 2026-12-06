# Proyecto Banco de Preguntas Pruebas Saber Pro

> **Aviso de vigencia:** `src/` conserva la **primera iteración** (monolito JavaFX + SQLite).
> La implementación de la segunda iteración se compone de `auth-service` (8081),
> `banco-service` (8082), `revision-service` (8083), `auditoria-service` (8084) y
> `simulacro-service` (8085, iteración 3).
> La validación estructural se ejecuta como pipeline embebido en `banco-service`; ya
> no existe `validacion-service`. Cada servicio tiene su propio `pom.xml` y base SQLite.
> Para iniciar el broker y los servicios, consulta sus README y `docker-compose.yml`.
>
> Documentación e índice de archivos: [`docs/README.md`](docs/README.md).
> Decisiones vigentes: [`docs/decisiones-iteracion-2.md`](docs/decisiones-iteracion-2.md).
> **SAD de entrega del Sprint 2:** [`entregables/sprint-2/SAD_Banco_Preguntas_Iteracion2.pdf`](entregables/sprint-2/SAD_Banco_Preguntas_Iteracion2.pdf) (fuente editable en la misma carpeta).

La primera iteración es una aplicación de escritorio en Java (JavaFX + SQLite)
construida siguiendo los principios SOLID, con Inversión de Dependencias como
eje central.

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
abren el *Banco de preguntas*: se selecciona una pregunta, se cargan sus datos
(Id, Nombre, Pregunta, Opciones, Respuesta correcta, Estado e historial de estados)
y se cambia su estado dentro de las transiciones válidas de la máquina de estados
(*Borrador*, *Pendiente de revisión*, *En revisión*, *Aprobada*, *Rechazada*,
*Publicada* y *Archivada*; una pregunta archivada no se puede reactivar y no hay
borrado físico). Cada cambio se registra en el historial con el usuario y la fecha,
y notifica automáticamente a dos vistas observadoras: el conteo de preguntas por
estado y una gráfica en pastel con los porcentajes.

| Rol MVC | Clase |
|---|---|
| Modelo (y sujeto observable) | `QuestionService` (extiende `Subject`, implementa `IQuestionService`) |
| Vista | `QuestionManagementView`, `QuestionStatisticsView`, `QuestionChartView` |
| Controlador | `QuestionController` |

**HE 3: Validación estructural** (patrón Pipeline / Tuberías y Filtros)

Un borrador de pregunta (`QuestionDraft`) atraviesa una tubería de filtros en
orden; cada filtro valida una regla y, si falla, la tubería se detiene y lanza
una `ValidationException` con los errores encontrados.

| Orden | Filtro | Requisito | Regla |
|---|---|---|---|
| 1 | `ContextFilter` | RF-08 | Toda pregunta debe tener contexto (mínimo 20 caracteres). |
| 2 | `DirectQuestionFilter` | RF-09 | Una única pregunta directa, con formato de pregunta (termina en `?`, un solo `?`). |
| 3 | `DistractorCountFilter` | RF-10 | Exactamente cuatro distractores (cinco opciones con la correcta). |
| 4 | `ForbiddenExpressionFilter` | RF-12 | Se prohíben "Todas las anteriores" y "Ninguna de las anteriores". |
| 5 | `DistractorFormatFilter` | RF-13 | Opciones no vacías, de al menos 3 caracteres, con mayúscula inicial y sin repetirse. |
| 6 | `CorrectAnswerFilter` | RF-11 | Una única respuesta correcta, con índice válido y no repetida entre las opciones. |

```java
QuestionPipeline pipeline = new QuestionPipeline();
try {
    pipeline.run(draft);              // borrador válido: lo devuelve
} catch (ValidationException e) {
    e.getErrors();                    // lista de mensajes "RF-xx: ..."
}
```

`QuestionPipeline` también acepta una lista de filtros propia
(`new QuestionPipeline(List<Filter>)`) para componer tuberías a la medida.
Por ahora el pipeline es una capa independiente: no está conectado a la interfaz.

## Arquitectura

```
src/main/java/com/unicauca/lisw2t2g08/
├── main/      MainApp (punto de entrada y composición de dependencias)
├── ui/        LoginView, RegisterView, MainMenuView (JavaFX)
│              QuestionController, QuestionManagementView, QuestionStatisticsView,
│              QuestionChartView, QuestionBankWindows
├── service/   IUserService, UserService y excepciones de negocio
│              IQuestionService, QuestionService
├── access/    IUserRepository, SQLiteUserRepository, DatabaseConnection, Argon2PasswordHasher
│              IQuestionRepository, SQLiteQuestionRepository, QuestionSampleData
├── domain/    User, Role, UserStatus, PasswordPolicy, IPasswordHasher
│              Question, QuestionDistractors, QuestionState, QuestionStatistics
│              QuestionDraft (borrador que recorre el pipeline)
├── pipeline/  Filter, QuestionPipeline, ValidationException (patrón Pipeline, HE 3)
│              ContextFilter, DirectQuestionFilter, DistractorCountFilter,
│              ForbiddenExpressionFilter, DistractorFormatFilter, CorrectAnswerFilter
└── infra/     Observer, Subject (patrón Observer)
```

Las capas superiores dependen de abstracciones (`IUserService`,
`IUserRepository`, `IPasswordHasher`, `IQuestionService`, `IQuestionRepository`),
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

Se crea (o reutiliza) el archivo SQLite `taller2.db` en la raíz del proyecto
(ignorado por git). La primera vez se precargan ocho preguntas de ejemplo en las
tablas `questions` y `question_options`.

## Pruebas unitarias

```bash
mvn test
```

Cubren `User`, `PasswordPolicy` y `UserService` (con repositorio y hasher
falsos), y en el banco de preguntas: `Question`, `QuestionState`,
`QuestionDistractors`, `QuestionStatistics`, `Subject`, `QuestionService` (con
`FakeQuestionRepository` y notificación a los observadores), `QuestionController`
(con un servicio falso) y `SQLiteQuestionRepository` (sobre SQLite en memoria,
incluida la persistencia del historial de estados).

Para HE 3 hay una clase de prueba por filtro (`ContextFilterTest`,
`DirectQuestionFilterTest`, `DistractorCountFilterTest`,
`ForbiddenExpressionFilterTest`, `DistractorFormatFilterTest`,
`CorrectAnswerFilterTest`) y `QuestionPipelineTest`, que valida la tubería de
punta a punta.

La mayoría de las pruebas usan dobles escritos a mano; además, Mockito genera
dobles sobre las abstracciones en `QuestionServiceMockitoTest` (`IQuestionRepository`:
interacciones, `ArgumentCaptor` de la auditoría y transición inválida) y en
`QuestionControllerMockitoTest` (`IQuestionService`: delegación de listar, buscar,
crear, modificar, consultar, cambiar estado, historial y estadísticas).



## Iteración 2: microservicios

El dominio se reparte en cinco servicios Spring Boot (base de datos SQLite propia cada uno) que se comunican por REST
y por eventos en RabbitMQ:

| Servicio | Puerto | Responsabilidad |
|---|---|---|
| `auth-service` | 8081 | Usuarios, login y token firmado |
| `banco-service` | 8082 | Preguntas, validación estructural embebida, ciclo de vida (patrón State), roles |
| `revision-service` | 8083 | Revisión por pares; ejecuta aprobar/rechazar en el Banco |
| `auditoria-service` | 8084 | Historial de preguntas a partir de los eventos del Banco |
| `simulacro-service` | 8085 | Simulacros: genera, resuelve y califica simulacros con preguntas publicadas (patrones Strategy y Builder) |

```bash
docker compose up -d --build                 # RabbitMQ y los cinco servicios (8081-8085)
mvn javafx:run                               # cliente de escritorio (login contra auth-service)
```

Para ejecutar los servicios manualmente con Maven (levantando solo RabbitMQ en contenedor):

```bash
docker compose up -d rabbitmq
cd auth-service && mvn spring-boot:run       # y lo mismo en banco-, revision- y auditoria-service
```

## Variables de entorno (secretos y broker)

Los cuatro servicios leen estos valores de variables de entorno. Si no se definen,
usan el valor de desarrollo de la tabla, así que el comportamiento local no cambia.

| Variable | Uso | Valor por defecto de desarrollo |
|---|---|---|
| `AUTH_TOKEN_SECRET` | Firma (auth) y verificación (banco, revisión, auditoría) del token. | `dev-secret-cambiar-en-produccion-0123456789` |
| `RABBITMQ_HOST` | Host del broker AMQP. | `localhost` |
| `RABBITMQ_PORT` | Puerto AMQP. | `5672` |
| `RABBITMQ_USERNAME` | Usuario del broker. | `guest` |
| `RABBITMQ_PASSWORD` | Contraseña del broker. | `guest` |

> Los cuatro servicios deben usar el **mismo** `AUTH_TOKEN_SECRET`; si no coincide,
> los tokens emitidos por `auth-service` se rechazan con 401. Fuera de desarrollo usa
> un secreto distinto y robusto (mínimo 16 caracteres) y credenciales de RabbitMQ
> propias. `docker-compose.yml` pasa `RABBITMQ_USERNAME` y `RABBITMQ_PASSWORD` al
> broker con los mismos valores por defecto.

Cada servicio tiene su `README.md`. La colección `postman/saberpro-microservicios.postman_collection.json` recorre el flujo completo.
El detalle del diseño está en `CONTEXTO_PROYECTO.md`; las decisiones, contratos y limitaciones, en `docs/decisiones-iteracion-2.md`.

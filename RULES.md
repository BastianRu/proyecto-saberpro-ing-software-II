# Reglas del Banco de Preguntas Saber Pro

> **Fuente:** código de los servicios y del cliente en la rama `main`, verificado el 2026-11-22. Cuando difiera un documento anterior, prevalece el código. Las rutas mostradas son relativas a la raíz del repositorio.

## Usuarios y token

| Código | Regla comprobable | Dónde se aplica |
|---|---|---|
| U-01 | Los roles admitidos son `ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR`, `DOCENTE`, `ESTUDIANTE`. | `auth-service/src/main/java/com/unicauca/lisw2t2g08/auth/domain/Role.java`; duplicados locales en servicios consumidores. |
| U-02 | El login es único; el repositorio persiste contraseñas hasheadas, nunca el valor recibido. | `auth-service/src/main/java/com/unicauca/lisw2t2g08/auth/config/AuthConfig.java`; `auth-service/src/main/java/com/unicauca/lisw2t2g08/auth/adapter/out/persistence/SQLiteUserRepository.java`; `auth-service/.../adapter/out/security/Argon2PasswordHasher.java`. |
| U-03 | La contraseña requiere al menos 6 caracteres, un dígito, una mayúscula y un carácter especial. | `auth-service/src/main/java/com/unicauca/lisw2t2g08/auth/domain/PasswordPolicy.java`. |
| U-04 | El token es `base64url(login|ROL|vencimiento).base64url(HMAC-SHA256)`; se verifica localmente en Banco, Revisión, Auditoría y Simulacros con secreto compartido. | `auth-service/.../application/TokenSigner.java`; `*/.../adapter/in/security/TokenVerifier.java`; propiedades `auth.token.secret`. |
| U-05 | El token debe llegar como `Authorization: Bearer <token>` y debe ser válido/no expirado. | `banco-service/.../adapter/in/security/BearerAuthFilter.java`; filtros equivalentes de Revisión, Auditoría y Simulacros. |
| U-06 | Login fallido responde 401 sin distinguir usuario inexistente, inactivo o contraseña errónea (el motivo exacto solo se publica a Auditoría, E-08); alta duplicada responde 409. | `auth-service/.../application/UserService.java`; `auth-service/.../adapter/in/rest/ApiExceptionHandler.java`. |
| U-07 | El secreto del token y la contraseña del broker no tienen valor por defecto ni están escritos en archivos versionados: el servicio no arranca sin `AUTH_TOKEN_SECRET` y Compose se detiene sin `AUTH_TOKEN_SECRET` y `RABBITMQ_PASSWORD`. `scripts/verificar-secretos.sh` lo comprueba. | `*/src/main/resources/application.properties`; `docker-compose.yml`; `.env.example`; ADR-018. |

## Preguntas

| Código | Regla comprobable | Dónde se aplica |
|---|---|---|
| P-01 | El identificador de pregunta es `P-###`; el Banco asigna el siguiente identificador según preguntas existentes. | `banco-service/src/main/java/com/unicauca/lisw2t2g08/banco/application/QuestionService.java`. |
| P-02 | Una pregunta nueva se guarda en `BORRADOR`; no existe operación de borrado físico. | `banco-service/.../application/QuestionService.java`; `banco-service/.../application/port/out/IQuestionRepository.java`. |
| P-03 | Solo se edita contenido en estado `BORRADOR`. | `banco-service/.../domain/Question.java`; `banco-service/.../domain/BorradorState.java`. |
| P-04 | La búsqueda admite texto, estado, dificultad, competencia, tema y subtema. | `banco-service/.../adapter/in/rest/QuestionController.java`; `banco-service/.../domain/QuestionCriteria.java`. |
| P-05 | La pregunta mantiene título, contexto, pregunta directa, opciones, índice correcto, justificación, bibliografía, competencia, tema, subtema y dificultad. | `banco-service/.../domain/Question.java`, `QuestionDraft.java`; `banco-service/.../config/BancoConfig.java`. |

## Validación estructural: Pipeline de siete filtros

Se ejecuta en orden y está embebido en `banco-service`; no hay servicio independiente de validación.

| Orden / código | Regla | Clase que la aplica |
|---|---|---|
| 1 — RF-08 | Contexto presente y, tras recortar espacios, al menos 20 caracteres. | `banco-service/src/main/java/com/unicauca/lisw2t2g08/banco/domain/pipeline/ContextFilter.java` |
| 2 — RF-09 | Pregunta directa con mínimo de longitud que aplica el filtro, termina en `?` y contiene un solo signo `?`. | `.../domain/pipeline/DirectQuestionFilter.java` |
| 3 — RF-10 | Exactamente cinco opciones en total. | `.../domain/pipeline/DistractorCountFilter.java` |
| 4 — RF-12 | Rechaza opciones equivalentes a «Todas las anteriores» y «Ninguna de las anteriores», con normalización indicada por el filtro. | `.../domain/pipeline/ForbiddenExpressionFilter.java` |
| 5 — RF-13 | Opciones no vacías, mínimo 3 caracteres, inicial mayúscula y no duplicadas sin distinguir capitalización. | `.../domain/pipeline/DistractorFormatFilter.java` |
| 6 — RF-11 | Índice correcto válido; opción correcta no vacía ni repetida. | `.../domain/pipeline/CorrectAnswerFilter.java` |
| 7 — RF-05 | Son obligatorios nombre, justificación, bibliografía, competencia, tema, subtema y dificultad. | `.../domain/pipeline/RequiredFieldsFilter.java` |

La secuencia está definida en `banco-service/src/main/java/com/unicauca/lisw2t2g08/banco/domain/pipeline/QuestionPipeline.java`. Si una regla falla, la excepción de validación se traduce a HTTP 422 por `banco-service/.../adapter/in/rest/ApiExceptionHandler.java`.

## Máquina de estados (State)

Estados implementados: `BORRADOR`, `PENDIENTE_REVISION`, `EN_REVISION`, `APROBADA`, `RECHAZADA`, `PUBLICADA`, `ARCHIVADA`.

| Estado origen | Transiciones válidas |
|---|---|
| `BORRADOR` | `PENDIENTE_REVISION` |
| `PENDIENTE_REVISION` | `EN_REVISION`, `BORRADOR` |
| `EN_REVISION` | `APROBADA`, `RECHAZADA` |
| `RECHAZADA` | `BORRADOR`, `ARCHIVADA` |
| `APROBADA` | `PUBLICADA`, `ARCHIVADA` |
| `PUBLICADA` | `ARCHIVADA` |
| `ARCHIVADA` | Ninguna; estado terminal. |

La jerarquía y las transiciones se encuentran en `banco-service/src/main/java/com/unicauca/lisw2t2g08/banco/domain/QuestionState.java`, `QuestionStates.java` y subclases `*State.java`. Los cambios efectivos se guardan en `questions` y se publican para consumidores; las lecturas históricas las ofrece `auditoria-service`.

## Permisos por cambio de estado

`PATCH /preguntas/{id}/estado` exige un token válido con rol `ADMINISTRADOR`, `AUTOR_PREGUNTAS` o `REVISOR`, y además cada rol solo puede hacer los cambios de esta tabla:

| Cambio de estado | `AUTOR_PREGUNTAS` | `REVISOR` | `ADMINISTRADOR` |
|---|---|---|---|
| `BORRADOR` → `PENDIENTE_REVISION` | Sí | No | Sí |
| `PENDIENTE_REVISION` → `BORRADOR` | Sí | No | Sí |
| `RECHAZADA` → `BORRADOR` | Sí | No | Sí |
| `PENDIENTE_REVISION` → `EN_REVISION` | No | Sí | Sí |
| `EN_REVISION` → `APROBADA` | No | Sí | Sí |
| `EN_REVISION` → `RECHAZADA` | No | Sí | Sí |
| `APROBADA` → `PUBLICADA` | No | No | Sí |
| `APROBADA` → `ARCHIVADA` | No | No | Sí |
| `RECHAZADA` → `ARCHIVADA` | No | No | Sí |
| `PUBLICADA` → `ARCHIVADA` | No | No | Sí |

Orden de comprobaciones en `QuestionService.changeState`: el controlador exige primero un rol autorizado a cambiar estados (`403` si no lo es); luego se busca la pregunta (`404`); si el estado destino es el mismo se devuelve sin cambios; si el cambio no es legal según la máquina de estados se responde `409` sin importar el rol; y si es legal pero el rol no lo tiene permitido se responde `403`. En los dos casos de error no se persiste ni se publica evento.

La política se implementa con el patrón Strategy en `banco-service/.../application/security/TransitionPermissionStrategy.java` (una estrategia por rol) y `TransitionAuthorizer.java` (contexto que deniega roles desconocidos), registrada en `banco-service/.../config/BancoConfig.java`. Ver `docs/adr/ADR-010-autorizacion-transiciones-por-rol.md`.

## Permisos por operación

| Operación | Permiso observado | Aplicación |
|---|---|---|
| Registrar usuario / iniciar sesión | Endpoints de Auth; el registro no exige sesión en la API actual. | `auth-service/.../adapter/in/rest/AuthController.java`. |
| Crear y editar pregunta (`POST /preguntas`, `PUT /preguntas/{id}`) | `ADMINISTRADOR`, `AUTOR_PREGUNTAS`. | `banco-service/.../adapter/in/rest/QuestionController.java`; `BearerAuthFilter` valida token. |
| Cambiar estado (`PATCH /preguntas/{id}/estado`) | `ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR`, limitado por la tabla de permisos por cambio de estado. | `banco-service/.../adapter/in/rest/QuestionController.java`; `banco-service/.../application/security/TransitionAuthorizer.java`. |
| Consultar preguntas, detalle y estadísticas | Se exige token válido por filtro; no se exige rol específico en el controlador. | `banco-service/.../adapter/in/security/BearerAuthFilter.java`, `adapter/in/rest/QuestionController.java`. |
| Gestionar revisión (`/revisiones/...`) | Revisor o administrador según operación; validación de rol en el controlador/servicio. | `revision-service/.../adapter/in/rest/ReviewController.java`, `revision-service/.../application/ReviewService.java`. |
| Consultar auditoría de una pregunta (`GET /auditoria/preguntas/{id}`) | Token válido; no se comparte información de credenciales. | `auditoria-service/.../adapter/in/security/BearerAuthFilter.java`, `.../adapter/in/rest/AuditController.java`. |
| Consultar la actividad de un usuario (`GET /auditoria/usuarios/{login}`): accesos y acciones sobre preguntas | Solo `ADMINISTRADOR`; otro rol recibe 403. | `auditoria-service/.../application/UserAuditService.java`; `.../adapter/in/rest/UserAuditController.java`. |

## Formato de evaluación de la revisión (`revision-service`, iteración 3)

> **Fuente:** código de `revision-service` en la rama `refactor/hexagonal-puertos-adaptadores`; rutas relativas a `revision-service/src/main/java/com/unicauca/lisw2t2g08/revision/`. Ver `docs/adr/ADR-017-formato-de-evaluacion-de-revision.md`.

| Código | Regla comprobable | Dónde se aplica |
|---|---|---|
| R-01 | El formato pide valorar cuatro criterios: `CLARIDAD`, `DISTRACTORES`, `COHERENCIA` y `CORRECCION_CONCEPTUAL`; deben estar todos, sin repetirse. | `domain/EvaluationCriterion.java`, `domain/EvaluationForm.java` |
| R-02 | Cada criterio se valora de 1 a 5 y puede llevar una observación opcional. La escala es provisional, por confirmar. | `domain/CriterionRating.java` |
| R-03 | No se aprueba ni se rechaza sin el formato completo: responde 400 y el Banco no se entera. | `domain/Review.java` (`assertCanBeCompletedBy`), `application/ReviewService.java` |
| R-04 | Rechazar sigue exigiendo observaciones generales, aunque el formato esté completo. | `domain/Review.java` |
| R-05 | El formato queda guardado con la revisión, junto con el cambio de estado y en una sola transacción, y sale en el historial de revisiones de la pregunta. Una revisión anterior al formato se lee sin él. | `adapter/out/persistence/SQLiteReviewRepository.java`, `adapter/in/rest/ReviewController.java` |

`POST /revisiones/{id}/dictamen` recibe `{"decision","observations","evaluation":[{"criterion","rating","observations"}]}` y `GET /revisiones/formato` publica los criterios y la escala.

## Simulacros (`simulacro-service`, iteración 3)

> **Fuente:** código de `simulacro-service` en la rama `refactor/hexagonal-puertos-adaptadores`; rutas relativas a `simulacro-service/src/main/java/com/unicauca/lisw2t2g08/simulacro/`. Ver `docs/adr/ADR-014-simulacro-service-strategy-builder.md`, ADR-015 y ADR-016.

| Código | Regla comprobable | Dónde se aplica |
|---|---|---|
| S-01 | Solo el rol `ESTUDIANTE` genera simulacros; cualquier otro rol recibe 403 sin que se llame al Banco. | `application/SimulacroService.java` |
| S-02 | Solo se usan preguntas en estado `PUBLICADA`, leídas del Banco con el token del estudiante; una pregunta no publicada que llegue por error se descarta. | `adapter/out/client/RestQuestionBankClient.java` |
| S-03 | Los filtros competencia, tema y dificultad son opcionales, se usan solos o combinados (todos deben cumplirse) y la comparación de texto ignora mayúsculas y espacios en los extremos. | `domain/SimulacroFilter.java`, `domain/*Criterion.java` |
| S-04 | La cantidad es obligatoria y mayor que cero; la dificultad válida es `BAJA`, `MEDIA` o `ALTA`. Una solicitud inválida responde 400 antes de llamar al Banco. | `domain/SimulacroBuilder.java` (`ensureComplete`), `application/SimulacroService.java` |
| S-05 | Las preguntas se eligen al azar y ninguna se repite dentro del mismo simulacro. | `domain/SimulacroBuilder.java` (`build`), `domain/Simulacro.java` |
| S-06 | Si las preguntas publicadas que cumplen los filtros son menos que la cantidad pedida, responde 422 con `requested` y `available` y no se guarda nada. | `domain/InsufficientQuestionsException.java`, `adapter/in/rest/ApiExceptionHandler.java` |
| S-07 | El simulacro guarda una copia de cada pregunta con su opción correcta; mientras está en curso, la respuesta al estudiante no incluye la opción correcta ni la justificación. | `adapter/out/persistence/SQLiteSimulacroRepository.java`, `adapter/in/rest/SimulacroController.java` |
| S-08 | El tiempo máximo es el de `simulacro.time-limit-minutes` (60 por defecto); es un valor provisional por confirmar. | `config/SimulacroConfig.java`, `application.properties` |

| S-09 | El tiempo máximo corre desde la generación: vence en `createdAt + timeLimit`. La respuesta incluye `deadline` y `remainingSeconds`. | `domain/Simulacro.java` (`deadline`, `remaining`) |
| S-10 | Solo se responde y se envía mientras el simulacro está `EN_CURSO` y antes del vencimiento; si no, responde 409 y no cambia nada. | `domain/Simulacro.java` (`ensureOpen`) |
| S-11 | Una pregunta tiene una sola respuesta: responder de nuevo la reemplaza. La opción debe existir y la pregunta ser del simulacro (400 si no). | `domain/Simulacro.java` (`answer`) |
| S-12 | Al enviar se califica: una pregunta sin responder cuenta como incorrecta. El puntaje son las acertadas sobre el total, con porcentaje a un decimal. | `domain/Simulacro.java` (`submit`, `score`), `domain/Score.java` |
| S-13 | Si se agota el tiempo sin enviar, se califica automáticamente con lo respondido, con la hora del vencimiento; ocurre al primer acceso posterior y queda guardado. | `domain/Simulacro.java` (`closeIfExpired`), `application/SimulacroService.java` |
| S-14 | Un simulacro calificado no se puede modificar ni enviar de nuevo (409). Una vez calificado, la respuesta muestra el puntaje y, por pregunta, la opción marcada, si acertó y la correcta. | `domain/Simulacro.java`, `adapter/in/rest/SimulacroController.java` |
| S-15 | Solo el estudiante dueño consulta, responde y envía su simulacro: otro rol o estudiante recibe 403 sin cambios; uno inexistente, 404. | `application/SimulacroService.java` (`loadOwned`) |
| S-16 | El historial lista solo los simulacros del estudiante autenticado, del más reciente al más antiguo, con fecha, filtros usados y puntaje (si está calificado); el detalle se abre con `GET /simulacros/{id}`. Otro rol recibe 403. | `application/SimulacroService.java` (`history`), `adapter/in/rest/SimulacroController.java` |
| S-17 | Las estadísticas y reportes consideran solo simulacros calificados. El promedio es el de los porcentajes de cada simulacro, con un decimal; la evolución va en orden cronológico de calificación. | `domain/Performance.java` |
| S-18 | Un simulacro vencido sin enviar cuenta como calificado con la hora del vencimiento; historial, estadísticas y reportes lo cierran en memoria y no guardan nada. | `application/SimulacroService.java`, `application/PerformanceService.java` |
| S-19 | El porcentaje por competencia es acertadas sobre presentadas (lo no respondido cuenta como incorrecto). La competencia se evalúa solo si tiene al menos `simulacro.performance.min-answered` respondidas (5 por defecto, provisional); si no, se informa sin porcentaje. | `domain/GroupPerformance.java`, `domain/ResultBreakdown.java` |
| S-20 | Se destacan la mejor y la peor competencia solo si hay al menos dos evaluadas con porcentajes distintos; un empate se resuelve por orden alfabético. | `domain/Performance.java` |
| S-21 | `ESTUDIANTE` ve solo sus estadísticas. `DOCENTE` y `ADMINISTRADOR` ven los reportes por estudiante y por competencia; un estudiante, un autor o un revisor reciben 403. El «coordinador» del enunciado lo cubren docente y administrador (por confirmar). | `application/PerformanceService.java` |
| S-22 | Sin token válido toda función responde 401; un rol o un dueño no permitido recibe 403 y el intento no cambia ningún dato. | `adapter/in/security/BearerAuthFilter.java`, `AccessControlTest` |
| S-23 | El desglose del desempeño propio por `competencia`, `tema` o `dificultad` (`GET /estadisticas/mias/desglose?por=...`) usa el mismo algoritmo para las tres (Template Method) y las mismas reglas de mínimo y de destacados; una dimensión inválida o ausente responde 400. | `domain/ResultBreakdown.java`, `domain/BreakdownDimension.java` |

Endpoints (todos con `Authorization: Bearer <token>`):

| Método | Ruta | Respuestas |
|---|---|---|
| `POST` | `/simulacros` — `{"competence","topic","difficulty","quantity"}` (los tres filtros son opcionales) | `201`, `400`, `401`, `403`, `422`, `503` (Banco sin respuesta) |
| `GET` | `/simulacros/{id}` | `200`, `401`, `403`, `404` |
| `PUT` | `/simulacros/{id}/respuestas/{preguntaId}` — `{"option": n}` (n desde 0) | `200`, `400`, `401`, `403`, `404`, `409` |
| `POST` | `/simulacros/{id}/enviar` | `200`, `401`, `403`, `404`, `409` |
| `GET` | `/simulacros` — historial propio | `200`, `401`, `403` |
| `GET` | `/estadisticas/mias` — cantidad, promedio y evolución | `200`, `401`, `403` |
| `GET` | `/estadisticas/mias/competencias` — aciertos por competencia, mejor y peor | `200`, `401`, `403` |
| `GET` | `/estadisticas/mias/desglose?por=competencia\|tema\|dificultad` | `200`, `400`, `401`, `403` |
| `GET` | `/reportes/estudiantes` — resumen de cada estudiante (docente, administrador) | `200`, `401`, `403` |
| `GET` | `/reportes/estudiantes/{login}` — detalle de un estudiante por competencia | `200`, `401`, `403` |
| `GET` | `/reportes/competencias` — competencias de todos los estudiantes juntos | `200`, `401`, `403` |

## Eventos y persistencia

| Código | Regla comprobable | Dónde se aplica |
|---|---|---|
| E-01 | Exchange topic durable `saberpro.events`. | Banco `.../config/AmqpConfig.java`; consumidores `.../config/AmqpConfig.java`. |
| E-02 | Banco publica `question.created` y `question.state-changed`. | `banco-service/.../adapter/out/messaging/RabbitEventPublisher.java`, `.../application/port/out/QuestionCreatedEvent.java`, `QuestionStateChangedEvent.java`. |
| E-03 | `auditoria.preguntas` consume `question.*`; Revisión `revision.preguntas` consume `question.state-changed`. | `auditoria-service/.../config/AmqpConfig.java`; `revision-service/.../config/AmqpConfig.java`. |
| E-04 | Consumidores descartan duplicados mediante `eventId` persistido. | `auditoria-service/.../config/AuditConfig.java` (`event_id UNIQUE`); `revision-service/.../config/ReviewConfig.java` (`processed_events`). |
| E-05 | Consumidores reintentan hasta 3 veces; no se declara cola DLQ. Al agotar, `default-requeue-rejected=false`. | `revision-service/src/main/resources/application.properties`; `auditoria-service/src/main/resources/application.properties`. |
| E-06 | Banco persiste la operación aunque falle la publicación del evento; no hay outbox transaccional (ventana residual si el proceso cae entre guardar el cambio y guardar el evento). | `banco-service/.../application/QuestionService.java`; ADR-021. |
| E-10 | Un evento que el broker no acepta se guarda en `pending_events` y un scheduler lo reenvía cada `banco.outbox.retry-interval-ms` (5 s por defecto) hasta que se entrega. | `banco-service/.../application/ReliableEventPublisher.java`; `.../adapter/out/persistence/SQLiteEventOutbox.java`; `.../adapter/in/scheduling/OutboxRelayScheduler.java`. |
| E-11 | Mientras haya eventos pendientes los nuevos se encolan detrás y el reenvío se detiene en el primer fallo: el broker recibe los eventos en el orden en que ocurrieron. La entrega es «al menos una vez»; los consumidores deduplican por `eventId` (E-04). | `banco-service/.../application/ReliableEventPublisher.java`. |
| E-07 | Cada servicio usa una base SQLite propia; no hay FK entre bases de servicios. | `*/config/*Config.java`; `application.properties`; `revision-service/.../config/ReviewConfig.java`; `auditoria-service/.../config/AuditConfig.java`. |
| E-08 | Auth publica `auth.login-succeeded` o `auth.login-failed` por cada intento de inicio de sesión (usuario, fecha, resultado y motivo; nunca la contraseña); `auditoria.accesos` consume `auth.*`. | `auth-service/.../adapter/out/messaging/RabbitAccessEventPublisher.java`; `auditoria-service/.../config/AmqpConfig.java`; ADR-020. |
| E-09 | Si no se puede publicar el evento de inicio de sesión, el login sigue su curso (correcto o rechazado); la auditoría no bloquea el acceso. | `auth-service/.../application/UserService.java` (`publishSafely`). |

## Errores HTTP relevantes

| Servicio | Situación | Código observado |
|---|---|---|
| Auth | Registro correcto / login correcto / login inválido / duplicado / petición inválida | 201 / 200 / 401 / 409 / 400 |
| Banco | Validación fallida / token ausente o incorrecto / rol insuficiente / pregunta inexistente | 422 / 401 / 403 / 404 |
| Revisión | Token no autorizado / operación no permitida / conflicto de estado / Banco no disponible | 401 / 403 / 409 / 503 |
| Auditoría | Consulta válida / token inválido / rol distinto de administrador en la consulta por usuario | 200 / 401 / 403 |
| Simulacros | Generado o consultado / solicitud inválida / token inválido / rol o dueño no permitido / simulacro inexistente / calificado o tiempo agotado / no hay suficientes preguntas / Banco sin respuesta | 201 o 200 / 400 / 401 / 403 / 404 / 409 / 422 / 503 |

Fuentes de traducción HTTP: `*/.../adapter/in/rest/ApiExceptionHandler.java` y `*Controller.java`. Los códigos pueden variar según endpoint; consultar contrato de cada servicio antes de depender de ellos.

## Reglas por decidir

1. Política de asignación de revisores (HU05); no está implementada según `docs/decisiones-iteracion-2.md`. El formato de evaluación (HU05.3) sí, con criterios y escala 1 a 5 propuestos y por confirmar (ADR-017).
2. Retención/recuperación de mensajes tras agotar los 3 reintentos y necesidad de DLQ.
3. Outbox transaccional que cierre la ventana residual de pérdida del reenvío (ADR-021) y reenvío para los eventos de Auth.
4. Persistencia y despliegue que permitan demostrar escalabilidad con varias instancias.
5. Gestión y rotación del secreto fuera de un entorno de desarrollo.
6. Reglas académicas adicionales de calidad pedagógica no comprobables en los filtros actuales.
7. Validar con el profesor cuáles patrones de diseño cuentan como «los vistos».
8. Duración del simulacro, si hay un máximo de preguntas por simulacro y que las preguntas sin responder cuenten como incorrectas (HU06.1 y HU06.2 las marcan «confirmar»); el reloj corre desde la generación (ADR-015).
9. Mínimo de preguntas respondidas para evaluar una competencia (5 provisional) y si «coordinadores» se cubre con docente y administrador (HU07.2 y HU07.3 los marcan «confirmar»); ADR-016.

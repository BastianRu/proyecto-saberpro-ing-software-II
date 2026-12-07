---
title: "Software Architecture Document (SAD)"
subtitle: "Banco de Preguntas Pruebas Saber Pro — Tercera iteración"
lang: es
---

| | |
|---|---|
| **Versión** | 0.4.0 (tercera iteración: simulacros, Keycloak, API Gateway y endurecimiento de la arquitectura) |
| **Sprint** | Sprint 3 |
| **Fecha** | 6 de diciembre de 2026 |
| **Autores** | Equipo «Sin Nombre» — Juan Manuel Meneses Daza, Juan Sebastian Muñoz Ruiz, Juan Sebastian Molano Bolaños, Santiago Rodríguez Bolaños |
| **Repositorio** | https://github.com/BastianRu/proyecto-saberpro-ing-software-II |
| **Tablero** | https://unicauca-team-vpqtq3w8.atlassian.net/ |
| **Institución** | Universidad del Cauca — FIET — Departamento de Sistemas — Ingeniería de Software II (2026.2) |
| **Sustituye a** | `entregables/historico/sprint-2/SAD_Banco_Preguntas_Iteracion2.pdf` (cuatro servicios), conservado como histórico en `entregables/historico/` |

Documento vivo, actualizado al final de cada Sprint como parte de la Definition of Done del proyecto. Se genera a partir de `docs/sad/` con `scripts/generar-sad.py`.

<!-- TOC -->

# 1. Propósito y alcance

Este documento describe la arquitectura de la tercera iteración del Banco de Preguntas Saber Pro, un sistema que gestiona de forma distribuida el ciclo de vida de preguntas de selección múltiple con única respuesta que preparan a estudiantes de Ingeniería de Sistemas para las pruebas de Estado Saber Pro, y que ahora también les permite practicar con simulacros y seguir su desempeño.

La primera iteración fue un monolito de escritorio (Java SE 17, JavaFX 21, SQLite) centrado en SOLID y en los patrones MVC, Observer, Pipeline y State. La segunda lo descompuso en cuatro microservicios Spring Boot con REST, mensajería asíncrona con RabbitMQ y una base SQLite por servicio. La tercera añade un quinto servicio, incorpora un proveedor de identidad estándar detrás de un API Gateway y endurece los cuatro existentes:

- **`simulacro-service` (nuevo, puerto 8085):** generación de simulacros con preguntas publicadas (HU06.1), resolución con tiempo máximo y calificación automática (HU06.2), historial (HU06.3), estadísticas individuales y fortalezas y debilidades por competencia (HU07.1, HU07.2) y reportes para docentes y administradores (HU07.3).
- **`revision-service`:** formato de evaluación obligatorio para aprobar o rechazar (HU05.3).
- **`auth-service` y `auditoria-service`:** los inicios de sesión, correctos y fallidos, se publican como eventos y Auditoría los registra; un administrador consulta la actividad de un usuario (SCRUM-62).
- **`banco-service`:** los eventos que el broker no acepta se guardan y se reenvían en orden (SCRUM-70).
- **`keycloak` (nuevo, puerto 8086):** proveedor de identidad OIDC con los cinco roles como roles de realm, clientes para el cliente de escritorio y para el aprovisionamiento de usuarios, y usuarios de demostración (ADR-023). El login del cliente pasa a ser OIDC y el `auth-service` mantiene sincronizado su directorio de usuarios con Keycloak.
- **`gateway-service` (nuevo, puerto 8080):** API Gateway con Spring Cloud Gateway; única entrada del cliente, valida el JWT de Keycloak y lo canjea por el token interno que verifican los servicios (ADR-024).
- **Transversal:** arquitectura de puertos y adaptadores en los cinco servicios (ADR-013), secretos fuera del repositorio (ADR-018) y tres patrones de diseño nuevos (Strategy y Builder, Template Method, Decorator).

## 1.1 Objetivos arquitectónicos

- **Autonomía y desacoplamiento.** Servicios independientes con base de datos propia y comunicación por REST o por eventos, sin clases compartidas.
- **Reglas de negocio aisladas de la tecnología.** El dominio y los casos de uso no conocen REST, SQLite ni RabbitMQ; esas piezas son adaptadores intercambiables (ADR-013).
- **Validación estructural confiable.** Una tubería de siete filtros valida cada pregunta antes de guardarla.
- **Trazabilidad y consistencia eventual.** Cada cambio de estado y cada inicio de sesión quedan en la auditoría; los eventos que no se pueden publicar se reenvían.
- **Identidad estándar y entrada única.** El login es OIDC contra Keycloak y todo el tráfico del cliente pasa por un API Gateway que autentica antes de enrutar (ADR-023, ADR-024).
- **Seguridad por rol y sin secretos en el repositorio.** Cada función declara quién la usa y una prueba lo comprueba.
- **Medibles.** Los escenarios de calidad (§2.2) llevan una medida en personas-hora o en minutos de la persona usuaria; son una propuesta pendiente de validar.

## 1.2 Fuera de alcance y límites conocidos

- **Asignación automática de revisores (HU05 avanzada)** y una rúbrica cuantitativa con puntajes: no están implementadas.
- **Cliente JavaFX:** usa Auth, Banco, Revisión, Auditoría y Simulacros por REST (ADR-009); tiene pantallas de simulacros, estadísticas individuales y reportes (`SimulacroView`, `PerformanceView`, `ReportsView`), y sus llamadas HTTP bloquean el hilo de JavaFX hasta 5 s (deuda DT1).
- **Varias copias de un servicio:** hoy cada servicio corre en una sola copia con su archivo SQLite. Limitación aceptada por decisión del equipo (ADR-022): se mantiene SQLite y una sola copia; el análisis con el camino a PostgreSQL queda documentado.
- **Entorno de producción y CI:** no existen; el sistema se ejecuta en local con Docker Compose y las pruebas con Maven. Keycloak y el gateway tampoco tienen réplicas, TLS ni revocación inmediata de sesiones: deshabilitar un usuario surte efecto cuando vencen su JWT (5 minutos) y el token interno (10 minutos).
- **Borrado físico de preguntas:** prohibido (RNF-16); las preguntas se archivan.

## 1.3 Referencias

- Repositorio: https://github.com/BastianRu/proyecto-saberpro-ing-software-II · Tablero: https://unicauca-team-vpqtq3w8.atlassian.net/
- Reglas comprobables del sistema: `RULES.md`. Decisiones: `docs/adr/`. Patrones: `docs/patrones.md`.
- Escenarios de calidad: `docs/escenarios-de-calidad.md`. Análisis de almacenamiento: `docs/analisis-almacenamiento.md`.
- Diagramas como código: `docs/diagramas/`. Ejecución: `docs/EJECUCION.md`. Pendientes: `docs/PENDIENTES.md`.

# 2. Stakeholders y atributos de calidad

## 2.1 Stakeholders

| Stakeholder | Rol | Interés principal |
|---|---|---|
| Docente titular / evaluador | Product Owner | Valor pedagógico, alineación con Saber Pro, rigor y completitud de requisitos. |
| Equipo de arquitectura | Arquitecto de software | Coherencia del diseño, contratos REST y AMQP limpios, patrones y decisiones registradas. |
| Desarrolladores del equipo | Equipo de desarrollo | Contratos estables, independencia de despliegue y una suite automatizada (689 pruebas entre servicios, gateway y cliente). |
| Docente formulador | Usuario final (autor) | Formular preguntas con retroalimentación inmediata sobre fallos de formato. |
| Revisor académico | Usuario final (revisor) | Evaluar por pares con un formato estructurado y aprobar o rechazar con trazabilidad. |
| Docente / coordinación académica | Usuario final (docente) | Reportes del desempeño de los estudiantes por persona y por competencia. |
| Estudiante de Ingeniería | Usuario final (estudiante) | Practicar con simulacros cronometrados y conocer sus fortalezas y debilidades. |
| Administrador de plataforma | Administrador | Gestión de usuarios y roles, y auditoría de eventos y de accesos. |
| Equipo de operaciones | Operaciones | Despliegue reproducible con Docker Compose, secretos fuera del repositorio y resiliencia ante caídas del broker. |

## 2.2 Atributos de calidad y escenarios

Los escenarios se redactan sin tecnicismos y con una medida en personas-hora o en minutos de la persona usuaria. **Todos los valores son una propuesta del equipo, pendiente de validar con el profesor.** La fuente es `docs/escenarios-de-calidad.md`.

<!-- ESCENARIOS -->

# 3. Vista de contexto (C4 — nivel 1)

Pregunta que responde: ¿quiénes usan el sistema y con qué sistemas externos se relaciona?

![Figura 1. Contexto del sistema](../diagramas/01-contexto-c4.png)

El Banco de Preguntas se presenta como una caja negra con cinco tipos de persona usuaria —autor, revisor, estudiante, docente y administrador— y dos sistemas externos: el broker RabbitMQ y el proveedor de identidad Keycloak. Las personas entran por el API Gateway (REST sobre HTTPS); el sistema publica y consume eventos por AMQP y delega la autenticación en Keycloak por OIDC.

# 4. Vista de contenedores (C4 — nivel 2)

Pregunta que responde: ¿qué unidades se despliegan, qué guarda cada una y cómo se comunican?

![Figura 2. Contenedores y bases por servicio](../diagramas/02-contenedores-c4.png)

| Servicio | Puerto | Responsabilidad | Base | Eventos |
|---|---|---|---|---|
| `keycloak` | 8086 | Proveedor de identidad OIDC: login, roles y emisión de JWT. | Realm `saberpro` versionado | — |
| `gateway-service` | 8080 | API Gateway: enruta, valida el JWT y emite el token interno. | — | — |
| `auth-service` | 8081 | Directorio de usuarios, contraseñas (Argon2id) y aprovisionamiento en Keycloak. | `auth.db` | Publica `auth.login-succeeded` y `auth.login-failed`. |
| `banco-service` | 8082 | Preguntas, validación estructural (7 filtros), ciclo de vida (State) y reenvío de eventos. | `banco.db` | Publica `question.created` y `question.state-changed`. |
| `revision-service` | 8083 | Revisión por pares con formato de evaluación; llama al Banco para cambiar el estado. | `revision.db` | Consume `question.state-changed`. |
| `auditoria-service` | 8084 | Historial por pregunta y actividad por usuario (solo administradores). | `auditoria.db` | Consume `question.*` y `auth.*`. |
| `simulacro-service` | 8085 | Simulacros, calificación, estadísticas y reportes; lee del Banco las preguntas publicadas. | `simulacro.db` | No usa RabbitMQ. |

Las llamadas síncronas son dos: Revisión → Banco (cambiar el estado con el token del revisor) y Simulacros → Banco (leer preguntas publicadas con el token del estudiante). Todo lo demás es asíncrono por eventos.

**Flujo de identidad.** El cliente pide un JWT a Keycloak a través del gateway (`/sso/...`). En cada petición a un servicio, el gateway verifica firma RS256 contra el JWKS del realm, emisor y vencimiento, toma el login y el rol de `realm_access`, y reescribe la cabecera con el token HMAC interno (ADR-003) que los servicios ya verifican. El JWT nunca llega a los servicios, y `auth-service` crea o actualiza al usuario en Keycloak al registrarlo.

# 5. Vista de componentes (C4 — nivel 3)

Pregunta que responde: ¿cómo se organiza cada servicio por dentro?

![Figura 3. Componentes por servicio (puertos y adaptadores)](../diagramas/03-componentes-c4.png)

## 5.1 Puertos y adaptadores

Los cinco servicios de negocio siguen la misma estructura (ADR-013); `gateway-service` es un módulo de infraestructura y no aplica el esquema hexagonal: tiene el filtro de intercambio de token, el verificador de JWT y la configuración de rutas.

| Capa | Contiene | Depende de |
|---|---|---|
| `domain` | Entidades, objetos de valor y reglas puras. | Nada. |
| `application` | Casos de uso y los **puertos**: interfaces de entrada (`port/in`) y de salida (`port/out`). | `domain`. |
| `adapter/in` | Controladores REST, filtros de seguridad y escuchas de mensajes. | Los puertos de entrada. |
| `adapter/out` | SQLite, RabbitMQ y clientes REST: implementan los puertos de salida. | Los puertos de salida. |
| `config` | Ensamblaje de dependencias (Spring). | Todo. |

**Regla de dependencia:** las flechas apuntan hacia adentro; `domain` y `application` no importan nada de `adapter`. En `simulacro-service` lo comprueba automáticamente `HexagonalDependencyRuleTest`. Consecuencia práctica: cambiar el almacenamiento o el broker toca adaptadores, no casos de uso (escenario QS15).

# 6. Diseño detallado (UML — nivel 4)

## 6.1 Modelo de dominio

Pregunta que responde: ¿cuáles son los conceptos de cada servicio y cómo se relacionan?

Cada servicio define su propio modelo, sin paquetes compartidos. En el Banco, `Question` es la entidad raíz; `QuestionDistractors` es un objeto de valor inmutable (cinco opciones y el índice correcto); `QuestionDraft` es un objeto de transferencia permisivo que recorre la tubería de filtros. En Revisión, `Review` gobierna las reglas (no autorrevisión, observaciones al rechazar) y `EvaluationForm` es **completo por construcción**: no se puede crear sin una valoración de 1 a 5 de cada uno de los cuatro criterios. En Auditoría, `AuditRecord` y `AccessRecord` son registros inmutables. En Simulacros, `Simulacro` guarda una **copia** de cada pregunta con su clave, de modo que cambiar la pregunta en el Banco no altera un simulacro ya generado.

![Figura 4. Dominio de banco-service: State y Pipeline](../diagramas/04-clases-banco.png)

![Figura 5. Dominios de Auth, Revisión, Auditoría y Simulacro](../diagramas/05-dominios-servicios.png)

## 6.2 Datos

![Figura 6. Tablas de cada base y referencias lógicas](../diagramas/06-er-bases.png)

Cada servicio es dueño de su base. Las referencias entre servicios son por identificador, sin claves foráneas entre bases (por ejemplo, `reviews.question_id` apunta a una pregunta del Banco solo por valor).

## 6.3 Flujos críticos

Pregunta que responde: ¿cómo se coordinan los servicios sin bloquear al usuario?

![Figura 7. Crear una pregunta, con el reenvío de eventos](../diagramas/07-secuencia-crear-pregunta.png)

![Figura 8. Revisión por pares con formato de evaluación](../diagramas/08-secuencia-revision-pares.png)

![Figura 9. Generar, resolver y calificar un simulacro](../diagramas/11-secuencia-simulacro.png)

![Figura 10. Inicio de sesión auditado y consulta del administrador](../diagramas/12-secuencia-login-auditado.png)

**Creación y revisión.** El cliente obtiene su token de `auth-service` y lo envía en `Authorization: Bearer`. El Banco valida el borrador con la tubería de filtros y guarda `P-###` en `BORRADOR` (201). Al pasar a `PENDIENTE_REVISION` publica `question.state-changed`; Revisión crea la revisión pendiente. El revisor la toma (Revisión llama al Banco con el token del revisor para pasar a `EN_REVISION`) y emite el dictamen con el formato de evaluación completo; solo entonces se llama al Banco para aprobar o rechazar. Auditoría guarda cada evento de forma idempotente por `eventId`.

**Simulacros.** El estudiante pide un simulacro; el servicio lee del Banco solo preguntas publicadas, elige al azar con el `SimulacroBuilder` y guarda el simulacro con una copia de las preguntas en una sola transacción. El tiempo máximo corre desde la generación. No hay proceso en segundo plano: si el tiempo se agotó, se califica al abrirlo, con la hora del vencimiento, de modo que el resultado es el mismo se consulte cuando se consulte (ADR-015). Los reportes solo leen y cierran en memoria los simulacros vencidos (ADR-016).

**Inicio de sesión.** Cada intento, correcto o fallido, se publica como evento con usuario, fecha y motivo del fallo, nunca con la contraseña. Si el broker no responde, el inicio de sesión continúa (ADR-020).

## 6.4 Ciclo de vida de la pregunta

![Figura 11. Estados de una pregunta (patrón State)](../diagramas/09-estados.png)

Siete estados: `BORRADOR` → `PENDIENTE_REVISION` → `EN_REVISION` → `APROBADA` | `RECHAZADA`; `PENDIENTE_REVISION` también puede volver a `BORRADOR`; `RECHAZADA` → `BORRADOR` | `ARCHIVADA`; `APROBADA` → `PUBLICADA` | `ARCHIVADA`; `PUBLICADA` → `ARCHIVADA`. `ARCHIVADA` es terminal. Una transición ilegal responde 409 para cualquier rol. Además, cada rol solo puede hacer los cambios que le asigna la tabla de permisos (`RULES.md`, patrón Strategy, ADR-010).

## 6.5 Patrones de diseño

![Figura 12. Patrones añadidos en la iteración 3](../diagramas/10-patrones-iteracion-3.png)

| Patrón | Dónde | Para qué | ADR |
|---|---|---|---|
| State + Flyweight | `banco-service`, `QuestionState` | Las transiciones las decide el estado actual, sin `switch` frágiles. | ADR-006 |
| Pipeline (tuberías y filtros) | `banco-service`, `QuestionPipeline` | Siete filtros independientes y acumulativos antes de guardar. | ADR-007 |
| Strategy | `banco-service`, permisos por rol; `simulacro-service`, `SelectionCriterion` | Intercambiar la regla (quién puede, cómo elegir preguntas) sin tocar al cliente. | ADR-010, ADR-014 |
| Builder | `simulacro-service`, `SimulacroBuilder` | Construir un simulacro válido paso a paso y rechazar uno incompleto. | ADR-014 |
| Template Method | `simulacro-service`, `ResultBreakdown` | El cálculo del desglose es fijo; las variantes solo cambian la dimensión (competencia, tema, dificultad). | ADR-019 |
| Decorator | `banco-service`, `ReliableEventPublisher` | Añadir reenvío al publicador de eventos sin cambiar a quien lo usa. | ADR-021 |
| Puertos y adaptadores | Los cinco servicios | Aislar el negocio de REST, SQLite y RabbitMQ. | ADR-013 |

Cada patrón con su justificación, su variante descartada y su código está en `docs/patrones.md`.

## 6.6 Seguridad

- **Identidad delegada en Keycloak.** El cliente se autentica por OIDC (concesión de contraseña del cliente público `saberpro-cli`); Keycloak emite un JWT RS256 con el rol en `realm_access.roles` (ADR-023). El registro en `auth-service` aprovisiona el usuario en Keycloak antes de guardarlo en `auth.db`; si Keycloak falla, responde 503 y no deja una cuenta inutilizable.
- **Token interno sin estado.** El gateway canjea el JWT por `base64url(login|ROL|vencimiento).base64url(HMAC-SHA256)`, que los servicios verifican localmente con el mismo secreto y sin consultar a Auth por petición (ADR-003). Un JWT presentado directamente a un servicio se rechaza.
- **Entrada única.** El cliente solo conoce el puerto 8080; el gateway aplica la autenticación antes de enrutar y responde 401 con el mismo cuerpo de error que los servicios (ADR-024).
- **Vencimiento en UTC.** El vencimiento viaja en el token sin zona horaria, por lo que el emisor y todos los verificadores deben medirlo contra UTC (`Clock.systemUTC()`).
- **Autorización por rol.** Cada función declara qué roles la usan; una matriz de prueba en cada servicio recorre todos los endpoints con los cinco roles y sin token, y comprueba que un intento rechazado no cambia ningún dato (QS1).
- **Contraseñas.** Argon2id; política de al menos seis caracteres con dígito, mayúscula y carácter especial. El inicio de sesión fallido responde un mensaje genérico: no revela si el usuario existe.
- **Secretos.** El secreto de firma y la contraseña del broker no tienen valor por defecto ni están en el repositorio; el servicio no arranca sin ellos y Compose se detiene. `scripts/verificar-secretos.sh` lo comprueba (ADR-018).
- **Auditoría de accesos.** Los intentos fallidos revelan qué cuentas existen y cuáles reciben ataques de adivinación, por eso solo los consulta un administrador (ADR-020).

# 7. Vista de despliegue

![Figura 13. Despliegue local con Docker Compose](../diagramas/13-despliegue.png)

## 7.1 Ambientes

| Ambiente | Propósito | Despliegue |
|---|---|---|
| Desarrollo local | Ejecución y pruebas del equipo. | `docker compose up` (RabbitMQ, Keycloak, el API Gateway y los cinco servicios, cada uno con su Dockerfile y su volumen) con las variables de `.env`; o Maven por servicio con RabbitMQ y Keycloak en contenedor; `mvn javafx:run` para el cliente, que apunta al gateway. |
| Integración / CI | Validar regresiones. | `mvn test` por servicio; no hay automatización en el repositorio. |
| Staging y producción | — | No configurados ni documentados. |

## 7.2 Tecnología

Java 17 (OpenJDK) · Spring Boot 3.3.5 (MVC, AMQP, Jackson) · Spring Cloud Gateway 2023.0.3 sobre WebFlux · Keycloak 26.0 (OIDC, JWT RS256) · SQLite 3.45.3.0 por JDBC · RabbitMQ 3.13 (exchange topic `saberpro.events`) · OpenJFX 21.0.2 · Argon2id (`argon2-jvm` 2.11) y HMAC-SHA256 · Docker Compose · PlantUML 1.2026.10 para los diagramas.

**Puertos:** 8080 (API Gateway), 8081 a 8085 (servicios), 8086 (Keycloak), 5672 (AMQP) y 15672 (panel de RabbitMQ). En un despliegue real solo debe publicarse el 8080.

# 8. Decisiones arquitectónicas (ADR)

Cada decisión significativa tiene su Architecture Decision Record en `docs/adr/`, con contexto, decisión, alternativas consideradas y consecuencias. La fecha de cada uno coincide con el historial de Git. La tabla se genera a partir de `docs/adr/README.md`, de modo que no puede quedar desactualizada respecto del índice.

<!-- ADR-TABLA -->

Los ADR-011 y ADR-012 no existen: son números sin uso que no se reasignan para no romper referencias. Todos los ADR de la iteración 3 (ADR-013 a ADR-024) están aceptados; los valores propuestos siguen pendientes de validación con el profesor.

# 9. Riesgos y deuda técnica

Matriz viva. Cambió respecto de la iteración 2: R1, R2 y R4 se atendieron en parte y aparecen dos riesgos nuevos que dejó la propia mitigación.

## 9.1 Riesgos arquitectónicos

| ID | Riesgo | Prob. | Impacto | Estado y mitigación |
|---|---|---|---|---|
| R1 | Pérdida de eventos del Banco si RabbitMQ no responde. | Baja | Medio | **Mitigado en parte (ADR-021).** Los eventos que el broker no acepta se guardan en `pending_events` y se reenvían en orden con entrega al menos una vez. Queda una ventana: si el proceso muere entre guardar el cambio y guardar el evento pendiente, el evento se pierde (la cola no es transaccional; ver DT3). |
| R2 | Concurrencia en SQLite con varias copias de un servicio. | Media | Alto | **Aceptado (ADR-022).** Una conexión compartida con `synchronized` solo protege dentro de un proceso. Se mantiene SQLite y una sola copia por servicio; migrar a PostgreSQL con piloto en Auditoría (54–80 h) queda como camino documentado. |
| R3 | Inconsistencia en Revisión si el Banco aprueba y falla su persistencia local. | Baja | Medio | Sin cambios. Incorporar compensación o confirmación asíncrona basada en un evento de respuesta. |
| R4 | Clave de firma del token por defecto en entornos no locales. | Baja | Alto | **Mitigado (ADR-018).** Sin valor por defecto: el servicio no arranca sin la clave. Persiste el riesgo de que `.env` se comparta o se filtre; `scripts/verificar-secretos.sh` permite comprobar que no haya secretos versionados. |
| R5 | Falta de observabilidad distribuida y de métricas. | Media | Medio | Sin cambios. Spring Boot Actuator, Micrometer y Prometheus/Grafana; sin fecha. |
| R6 | **Nuevo.** Un evento que el broker rechaza siempre («envenenado») bloquea la cola de reenvío del Banco, porque se conserva el orden y el reenvío se detiene en el primer fallo. | Baja | Medio | Sin alerta hoy. El campo `attempts` y `last_error` de `pending_events` permiten detectarlo; falta una alarma o un límite de intentos. |
| R7 | Los eventos de inicio de sesión no se reenvían: si el broker está caído, el intento no queda en la auditoría. | Media | Bajo | Aceptado en ADR-020: el inicio de sesión nunca debe depender del broker. Replicar la cola de reenvío en `auth-service` es posible si el equipo lo pide. |
| R8 | **Nuevo.** El API Gateway y Keycloak son puntos únicos de fallo: sin réplicas, su caída deja sin acceso a la aplicación. | Media | Alto | Aceptado para el alcance del curso (ADR-024). En producción: réplicas del gateway, Keycloak en modo cluster y TLS en el borde. |
| R9 | **Nuevo.** Los usuarios viven en dos lugares (Keycloak y `auth.db`); una baja o un cambio de contraseña hecho solo en la consola deja el directorio desactualizado. | Media | Medio | Aceptado en ADR-023. El alta mantiene ambos sincronizados; una sincronización inversa (eventos de Keycloak o consulta periódica) queda como evolución. |
| R10 | **Nuevo.** Deshabilitar un usuario no corta su sesión de inmediato: conserva el acceso hasta que vencen su JWT y el token interno. | Media | Medio | Aceptado en ADR-023. Reducir la vigencia o consultar el estado del usuario en el gateway lo mitiga, a costa de una llamada por petición. |

## 9.2 Deuda técnica registrada

| ID | Descripción | Origen | Impacto | Estado |
|---|---|---|---|---|
| DT1 | El cliente JavaFX ya tiene pantallas de simulacros, estadísticas individuales y reportes (`SimulacroView`, `PerformanceView`, `ReportsView`), pero sus llamadas HTTP bloquean el hilo de JavaFX. | Sprint 2 | Medio | **Resuelto en el Sprint 3** (SCRUM-68, ADR-009): Banco, Revisión, Auditoría y Simulacros se usan por REST; queda pendiente pasar las llamadas HTTP a segundo plano. |
| DT2 | Las preguntas de ejemplo (`banco.sample-data`), cuando se activan (desactivadas por defecto), se precargan sin emitir eventos. | Sprint 2 | Bajo | Pendiente. |
| DT3 | La cola de reenvío no es transaccional (no hay Transactional Outbox): el cambio y el evento pendiente se guardan en dos pasos. | Sprint 2 | Medio | **Reducida en el Sprint 3** (ADR-021); el cierre completo exige guardar ambos en una misma transacción. |
| DT4 | No hay prueba de punta a punta automatizada: el script `scripts/e2e.sh` se retiró (commit `00822c3`). | Sprint 2 | Medio | Pendiente; ver también DT7. |
| DT5 | **Nueva.** La colección de Postman no incluye los endpoints de simulacros, estadísticas y reportes. | Sprint 3 | Bajo | Pendiente. |
| DT6 | **Nueva.** No hay integración continua: las pruebas se ejecutan a mano con Maven. | Sprint 3 | Medio | Pendiente. |
| DT7 | Los comportamientos que dependen de un RabbitMQ real (reenvío, consumo idempotente) están probados con dobles de prueba; no hay prueba contra un broker real. | Sprint 3 | Medio | Pendiente; exige Docker en marcha. |
| DT8 | **Nueva.** La integración con Keycloak y el gateway está verificada contra los contenedores reales, pero no hay prueba automatizada de punta a punta (login OIDC → gateway → servicio). | Sprint 3 | Medio | Pendiente; ver DT4. |
| DT9 | **Nueva.** El endpoint `/login` de `auth-service` sigue emitiendo el token interno con la contraseña de `auth.db`; el cliente ya no lo usa y los puertos 8081–8085 siguen publicados. | Sprint 3 | Medio | Pendiente: retirar el endpoint heredado y cerrar los puertos antes de producción. |

# 10. Glosario

| Término | Definición |
|---|---|
| SAD | Software Architecture Document: documento de arquitectura de software estructurado bajo los lineamientos de IEEE 1471. |
| ADR | Architecture Decision Record: registro de una decisión arquitectónica con contexto, alternativas y consecuencias. |
| C4 | Modelo de cuatro niveles de visualización jerárquica de software: contexto, contenedores, componentes y código. |
| QAW | Quality Attribute Workshop: método para elicitar atributos de calidad y escenarios medibles. |
| DoD | Definition of Done: criterios formales para considerar terminada una historia o un artefacto. |
| AMQP | Advanced Message Queuing Protocol: protocolo de mensajería asíncrona que implementa RabbitMQ. |
| Token stateless | Token compacto firmado con HMAC-SHA256 que viaja en `Authorization` sin sesión en el servidor. |
| OIDC | OpenID Connect: capa de identidad sobre OAuth 2.0 con la que el cliente obtiene un JWT de Keycloak. |
| JWT | JSON Web Token: credencial firmada (RS256 en Keycloak) que declara emisor, vencimiento, usuario y roles. |
| Realm | Espacio aislado de Keycloak con sus propios usuarios, roles y clientes; aquí, `saberpro`. |
| API Gateway | Punto único de entrada que enruta las peticiones del cliente y aplica la autenticación en el borde. |
| Argon2id | Función de derivación de claves ganadora del Password Hashing Competition, resistente a la fuerza bruta. |
| Database per Service | Patrón en el que cada microservicio es dueño exclusivo de su almacenamiento. |
| Puertos y adaptadores | Arquitectura hexagonal: el dominio y los casos de uso dependen de interfaces (puertos); REST, SQLite y RabbitMQ son adaptadores que las implementan. |
| Pipeline | Patrón de tuberías y filtros: procesa un dato a través de filtros independientes en secuencia. |
| State | Patrón GoF que modela los estados de un objeto como clases polimórficas con transiciones explícitas. |
| Flyweight | Patrón GoF que ahorra memoria compartiendo instancias inmutables; aquí, los estados. |
| Strategy | Patrón GoF que encapsula una familia de algoritmos intercambiables detrás de una interfaz. |
| Builder | Patrón GoF que construye un objeto complejo paso a paso y valida que esté completo antes de entregarlo. |
| Template Method | Patrón GoF en el que una clase base fija el esqueleto de un algoritmo y las subclases definen los pasos variables. |
| Decorator | Patrón GoF que añade comportamiento a un objeto envolviéndolo, sin cambiar su interfaz. |
| Simulacro | Conjunto de preguntas publicadas que un estudiante resuelve con un tiempo máximo (60 minutos por defecto) y que se califica automáticamente. |
| Dictamen | Decisión de un revisor sobre una pregunta: aprobar o rechazar, con el formato de evaluación completo. |
| Idempotencia | Propiedad por la que procesar el mismo evento más de una vez produce el mismo efecto que procesarlo una vez (aquí, por `eventId`). |
| Entrega al menos una vez | Garantía de que un evento se entrega una o más veces; exige consumidores idempotentes. |
| Evento envenenado | Evento que el broker rechaza siempre y que, en una cola ordenada, impide enviar los siguientes. |
| DTO | Data Transfer Object: estructura que cruza una frontera sin exponer entidades internas del dominio. |

# Anexo A. Cómo se mantiene este documento

1. **Cada Sprint**, en el Sprint Review, revisar si alguna historia cambió la arquitectura.
2. Si **sí**, actualizar la sección afectada (C4, UML, despliegue) en el mismo cambio que el código.
3. Si la decisión es **significativa** (tecnología, patrón, integración), registrar un ADR.
4. El SAD forma parte de la **Definition of Done** del proyecto.
5. **Cómo se regenera:** los diagramas están en `docs/diagramas/*.puml` (`docs/diagramas/README.md` da el comando). El SAD se escribe en `docs/sad/SAD.md`; `python3 scripts/generar-sad.py` lo ensambla con la tabla de ADR y los escenarios, lo convierte a DOCX y PDF y lo deja en `entregables/sprint-3/`. Requiere `pandoc` y LibreOffice.
6. **Versionar** con una etiqueta de Git al cerrar cada Sprint.

# Anexo B. Trazabilidad entre iteraciones y SAD

| Iteración | Cambios con impacto arquitectónico | Secciones | Referencia |
|---|---|---|---|
| Iteración 1 | Cliente JavaFX, persistencia local SQLite y patrones MVC, Observer, Pipeline y State. | §1, §6 | `README.md` (cliente); ADR-009 |
| Iteración 2 | Servicios auth, banco, revisión y auditoría; mensajería RabbitMQ; validación embebida; ciclo de vida con State. | §3 a §9 | `docs/decisiones-iteracion-2.md`; ADR-001 a ADR-010 |
| Iteración 3 | Servicio de simulacros (HU06, HU07); formato de evaluación (HU05.3); auditoría de accesos; puertos y adaptadores; secretos; reenvío de eventos; análisis de almacenamiento; Keycloak y API Gateway. | Todas | ADR-013 a ADR-024; `docs/patrones.md` |
| Siguiente | Pantallas del cliente para simulacros y reportes; confirmar con el profesor la limitación de SQLite (ADR-022); outbox transaccional. | §4, §6, §9 | `docs/PENDIENTES.md` |

# Anexo C. Herramientas

| Propósito | Herramienta | Formato |
|---|---|---|
| Diagramas C4 y UML de este SAD | PlantUML 1.2026.10 con la biblioteca C4 incluida | `docs/diagramas/*.puml` y `*.png` |
| Ensamblado del documento | Python 3, pandoc y LibreOffice | `scripts/generar-sad.py` |
| Pruebas automatizadas | JUnit 5, Spring MockMvc y Maven | `mvn test` por servicio (689 pruebas entre servicios, gateway y cliente) |
| Pruebas y contratos HTTP | Postman | `postman/saberpro-microservicios.postman_collection.json` |
| Mensajería, identidad y despliegue local | Docker Compose, RabbitMQ y Keycloak | `docker-compose.yml`, `keycloak/realm-saberpro.json`, `.env.example` |
| Control de secretos | Script de verificación | `scripts/verificar-secretos.sh` |
| Decisiones | Markdown | `docs/adr/` |

> **Definition of Done.** Una historia no está terminada si cambió la arquitectura y este SAD y sus ADR no reflejan ese cambio en el mismo cambio de código.

<!-- ANEXO-HISTORIAS -->

Fin del SAD — Universidad del Cauca, FIET, Departamento de Sistemas, Ingeniería de Software II


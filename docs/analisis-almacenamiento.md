# Análisis: almacenamiento que admita varias copias de un servicio (SCRUM-71)

> Fecha: 2026-12-06. Estado: propuesta para decisión del equipo. Las horas son **estimaciones** de horas-persona de un desarrollador que ya conoce el código, no mediciones; se validan con el piloto (ver §6).

## 1. Problema

Cada servicio guarda en un archivo SQLite (ADR-002) y mantiene **una única `Connection` JDBC por proceso**, compartida por todos los threads y protegida con métodos `synchronized`. Ejecutar dos copias (réplicas) de un mismo servicio en paralelo, por ejemplo detrás de un balanceador, plantea dos problemas distintos:

1. **Acceso al almacenamiento.** SQLite en un archivo admite varios procesos solo en el mismo equipo y sobre un sistema de archivos local; los escritores se serializan y no se recomienda sobre sistemas de archivos de red. Con réplicas en otro host, cada copia tendría su propio archivo y los datos divergirían.
2. **Control de concurrencia en la aplicación.** Varias reglas de negocio se protegen hoy con `synchronized`, que solo excluye mutuamente a los threads **de un mismo proceso**. Con dos procesos la exclusión desaparece aunque el almacenamiento se cambie. Este es el costo que más se subestima.

Cambiar de motor resuelve el punto 1; el punto 2 exige además cambiar cómo se garantizan las invariantes (restricciones en la base de datos, actualizaciones condicionales, secuencias).

## 2. Estado actual (medido en el código)

| Servicio | Repositorios JDBC | Líneas JDBC | SQL propio de SQLite | Transacciones manuales | `synchronized` en `application` | Archivos de prueba que usan SQLite |
|---|---|---|---|---|---|---|
| `auth-service` | 1 | 123 | `AUTOINCREMENT`, `getGeneratedKeys` | 0 | 0 (3 en el repositorio) | 1 |
| `auditoria-service` | 2 | 135 | `INSERT OR IGNORE` ×2, `AUTOINCREMENT` ×2 | 0 | 0 | 4 |
| `simulacro-service` | 1 | 237 | ninguno | 3 bloques | 3 métodos (`get`, `answer`, `submit`) | 5 |
| `revision-service` | 1 | 211 | `INSERT OR IGNORE`, `AUTOINCREMENT`, `getGeneratedKeys` | 2 bloques | 2 métodos (`take`, `submitVerdict`) | 3 |
| `banco-service` | 2 (preguntas y cola de eventos) | 348 | `AUTOINCREMENT` | 1 bloque | 1 método (`createQuestion`) + `ReliableEventPublisher` | 6 |

La arquitectura hexagonal juega a favor: el acceso a datos está confinado a los adaptadores `adapter/out/persistence`, y los puertos (`IUserRepository`, `IQuestionRepository`, …) no cambian. El cambio de motor es **añadir un adaptador**, no reescribir los casos de uso. Lo que sí toca la capa `application` es el punto 2.

## 3. Qué se rompería con dos copias, por servicio

| Servicio | Invariante hoy protegida por `synchronized` / archivo único | Qué pasa con dos copias | Cómo se garantiza sin `synchronized` |
|---|---|---|---|
| `banco` | `nextId()` lee **todas** las preguntas, toma el máximo y suma 1; `createQuestion` es `synchronized`. | Dos copias calculan el mismo `P-007`; la segunda falla por la clave primaria (500). | Secuencia de la base de datos y formato `P-%03d` sobre ella; migrar la numeración existente. |
| `banco` | `ReliableEventPublisher` y el scheduler de reenvío (SCRUM-70) comparten un cerrojo en memoria. | Ambas copias reenvían las mismas filas de `pending_events`: duplicados (tolerados por `eventId`) y **orden roto** entre copias. | Reclamar filas con `SELECT … FOR UPDATE SKIP LOCKED`, o un único reenviador designado por un candado en la base. |
| `revision` | `take` y `submitVerdict` son `synchronized` para que dos revisores no tomen la misma revisión. Además llaman al Banco **antes** de persistir. | Dos revisores toman la misma revisión en copias distintas; ambos cambian el estado en el Banco. | `UPDATE … WHERE id = ? AND status = 'PENDIENTE'` y comprobar filas afectadas (actualización condicional / bloqueo optimista); decidir qué hacer si el Banco ya cambió. |
| `simulacro` | `get` (calificación perezosa por vencimiento), `answer` y `submit` son `synchronized`. | Dos `submit` simultáneos califican dos veces; carrera entre la calificación por vencimiento y una respuesta. | `UPDATE … WHERE status = 'EN_CURSO'` o columna de versión; la calificación debe ser idempotente por construcción (ya lo es por usar la hora de vencimiento). |
| `auth` | El login es único por `UNIQUE` en la tabla, pero `register` primero consulta y luego inserta. | Carrera consulta-inserción entre copias: el que pierde recibe 500 en lugar de 409. | Capturar la violación de unicidad y traducirla a `UserAlreadyExistsException`. |
| `auditoria` | Idempotencia por `event_id UNIQUE` + `INSERT OR IGNORE`. | **Nada se rompe:** la restricción vive en la base y las copias consumen de la misma cola (consumidores competidores). | `ON CONFLICT (event_id) DO NOTHING` (válido en SQLite ≥ 3.24 y PostgreSQL). |

Otros puntos comunes: el token HMAC es sin estado (las copias lo verifican con el mismo secreto, sin cambios); y `docker-compose.yml` publica un puerto fijo por servicio (`8081:8081`), de modo que dos copias exigen un balanceador o puertos distintos.

## 4. Opciones

| Opción | Qué es | Admite copias | Esfuerzo | Límites |
|---|---|---|---|---|
| **A. Mantener SQLite** | Sin cambios. | No. | 0 | Cumple solo si el profesor acepta la limitación (ADR-002). |
| **B. SQLite compartido en WAL** | Mismo archivo en un volumen local, `journal_mode=WAL` y `busy_timeout`. | Solo en **un mismo host**. | Bajo (1–2 h por servicio) | Los escritores se serializan; no sirve entre hosts ni en sistemas de archivos de red; **no resuelve el punto 2** de §1. Es una mejora paliativa, no una solución. |
| **C. PostgreSQL** | Un servidor, una base (o esquema) por servicio. | Sí, en varios hosts. | Medio (§5) | Un contenedor más, con credenciales (se rigen por ADR-018) y almacenamiento persistente. |
| **D. MariaDB** | Equivalente a C. | Sí. | Similar a C | `SKIP LOCKED` solo desde 10.6; `INSERT IGNORE` en lugar de `ON CONFLICT`. |

**Recomendación: C (PostgreSQL).** Soporta `ON CONFLICT`, secuencias, `SKIP LOCKED` y bloqueo de filas, que son justo lo que piden las invariantes de §3; el SAD ya lo menciona junto a MariaDB como expectativa a validar frente al enunciado (ADR-002), y Spring Boot lo integra con un pool de conexiones (HikariCP) sin código propio. D es equivalente y válida si el enunciado exige MariaDB; la diferencia de esfuerzo es pequeña.

Se propone **conservar el adaptador SQLite** y añadir el de PostgreSQL, elegido por configuración: las 476 pruebas actuales de los cinco servicios (la mayoría sin base de datos y el resto con SQLite en memoria) siguen corriendo sin Docker, y el adaptador nuevo se prueba aparte.

## 5. Esfuerzo estimado (opción C)

| Parte | Trabajo | Horas |
|---|---|---|
| **Común (una vez)** | Dependencia del driver y `DataSource` con pool; servicio PostgreSQL en `docker-compose.yml` con volumen, `healthcheck` y credenciales en `.env`/`.env.example` (ADR-018); herramienta de migraciones de esquema (Flyway) en lugar de `CREATE TABLE IF NOT EXISTS`; infraestructura de pruebas del adaptador (Testcontainers o equivalente, requiere Docker); documentación. | 12–18 |
| `auditoria` | Adaptador de 2 repositorios, `ON CONFLICT`, identidad en lugar de `AUTOINCREMENT`, pruebas. Sin cambios en `application`. | 4–6 |
| `auth` | Adaptador, traducir violación de unicidad a 409, pruebas incluida la carrera de registro. | 4–6 |
| `simulacro` | Adaptador, actualización condicional / versión en `answer` y `submit`, retirar `synchronized`, prueba de concurrencia con dos servicios sobre la misma base. | 8–12 |
| `revision` | Adaptador, reclamo condicional en `take` y `submitVerdict`, decidir y probar el orden respecto de la llamada al Banco, retirar `synchronized`. | 10–14 |
| `banco` | Adaptador de preguntas y cola, secuencia de ids y migración de la numeración, reenvío con `SKIP LOCKED` (o reenviador único), retirar `synchronized`, pruebas. | 16–24 |
| **Total** | | **54–80 h** |

Supuestos: un desarrollador que conoce el código; sin balanceador (agregarlo, por ejemplo con nginx, suma 4–6 h); sin migración de datos de producción (hoy no hay); sin pruebas de carga. El mayor riesgo de la estimación está en `banco` y `revision`, porque el cambio no es mecánico sino de diseño de la concurrencia.

## 6. Piloto propuesto: `auditoria-service` con dos copias

Es el servicio con menos riesgo y la mejor prueba de la infraestructura común:

- No tiene invariantes de aplicación que cambiar: la idempotencia ya está en la base de datos.
- Las dos copias consumen de la misma cola `auditoria.accesos` y `auditoria.preguntas` (consumidores competidores, sin cambios en RabbitMQ).
- Entrega la parte común de §5 (12–18 h), que se reutiliza en los demás servicios; el piloto completo cuesta unas **16–24 h**.
- Criterio de éxito: con dos copias en marcha se publican N eventos, incluidos duplicados deliberados, y la tabla contiene exactamente los registros únicos; ambas copias responden las consultas con los mismos datos.

El piloto **requiere el daemon de Docker** (hoy desactivado a propósito), un contenedor PostgreSQL y ADR-018 para sus credenciales.

## 7. Decisión pendiente

Hay que decidir (equipo y, por lo que registra `docs/PENDIENTES.md`, el profesor) si la limitación se acepta (A) o se corrige (C), y en ese caso si se hace el piloto. Ver `docs/adr/ADR-022-almacenamiento-para-varias-copias.md`.

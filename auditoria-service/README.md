# auditoria-service

Microservicio de **Auditoría e Historial** (puerto `8084`, base de datos propia `auditoria.db`).

## Cómo funciona
- Su cola `auditoria.preguntas` se enlaza al exchange `saberpro.events` con `question.*`: recibe `QuestionCreated` y `QuestionStateChanged`.
- Guarda cada evento (usuario, fecha, estado anterior y nuevo como texto). **Es idempotente**: `event_id` es `UNIQUE`, así que una entrega duplicada del broker no genera un segundo registro.
- Si el servicio está caído, los eventos esperan en la cola y se procesan al volver (consistencia eventual).
- Su cola `auditoria.accesos` se enlaza con `auth.*`: recibe cada inicio de sesión, correcto o fallido, que publica `auth-service` (usuario, fecha, resultado y motivo del fallo). También es idempotente.
- Un mensaje que falla se reintenta 3 veces y luego se descarta, para no bloquear la cola.

## Endpoint
| Método | Ruta | Respuestas |
|---|---|---|
| `GET` | `/auditoria/preguntas/{id}` (con `Authorization: Bearer <token>`) | `200` con la lista cronológica (vacía si no hay registros), `401` |
| `GET` | `/auditoria/usuarios/{login}` (solo `ADMINISTRADOR`) | `200` con `accesses` (inicios de sesión: `successful`, `reason`, `occurredAt`) y `actions` (cambios de estado hechos por ese usuario, p. ej. tomar, aprobar o rechazar una revisión), ambos cronológicos y vacíos si no hay registros; `401`; `403` para otros roles |

Decisión y alternativas: `docs/adr/ADR-020-auditoria-de-accesos-y-actividad-por-usuario.md`.

## Ejecución
```bash
docker compose up -d rabbitmq        # RabbitMQ (desde la raíz)
cd auditoria-service
mvn test
mvn spring-boot:run         # http://localhost:8084
```

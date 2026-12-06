# ADR-020: Auditoría de accesos y consulta de actividad por usuario

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `efece5c`)

## Contexto

SCRUM-62 pide que la auditoría registre los inicios de sesión (correctos y fallidos, con usuario y fecha) y las acciones de revisión (tomar, aprobar, rechazar, con revisor y fecha), y que el registro se pueda consultar por pregunta o por usuario.

Lo que ya existía: `auditoria-service` consume `question.*` del Banco y guarda cada cambio de estado con el login de quien actuó. Tomar, aprobar y rechazar **son** cambios de estado (`EN_REVISION`, `APROBADA`, `RECHAZADA`), así que ya quedaban registrados con revisor y fecha, y la consulta por pregunta (`GET /auditoria/preguntas/{id}`) ya existía. Faltaban los inicios de sesión y la consulta por usuario.

## Decisión

- **`auth-service` publica un evento por intento de inicio de sesión** en el exchange `saberpro.events`: `auth.login-succeeded` o `auth.login-failed`, con `eventId`, `username`, `successful`, `reason` y `occurredAt`. Nunca lleva la contraseña. Se publica mediante un puerto de salida (`IAccessEventPublisher`) con un adaptador RabbitMQ, igual que el Banco, de modo que la capa `application` no conoce el broker.
- **El motivo exacto solo viaja en el evento.** La respuesta HTTP al cliente sigue siendo genérica (regla U-06) para no revelar si un login existe; el motivo (`USUARIO_INEXISTENTE`, `USUARIO_INACTIVO`, `CONTRASENA_INCORRECTA`) queda en Auditoría, que solo consulta un administrador.
- **El inicio de sesión no depende del broker.** Si publicar falla, se registra una advertencia en el log y el login continúa con su resultado normal. La auditoría es secundaria frente a la autenticación: que RabbitMQ esté caído no debe impedir entrar al sistema.
- **Auditoría guarda los accesos en su propia tabla** `access_records` (con puerto `IAccessRepository`), no en `audit_records`: un acceso no tiene `questionId` y mezclarlos obligaría a volverlo opcional en un registro que lo exige. La cola es `auditoria.accesos`, enlazada con `auth.*`; es idempotente por `event_id UNIQUE`, igual que la de preguntas.
- **Consulta por usuario:** `GET /auditoria/usuarios/{login}` devuelve `accesses` (inicios de sesión) y `actions` (cambios de estado hechos por ese login, es decir, lo que revisó). Rol: solo `ADMINISTRADOR`; cualquier otro recibe 403.
- Se agregó un índice por `username` en ambas tablas porque la consulta por usuario es ahora un acceso frecuente.

## Alternativas consideradas

- **Que Auditoría consulte a Auth por HTTP:** acopla los servicios y no deja rastro de los intentos fallidos, que Auth hoy no guarda. Un evento mantiene el patrón de ADR-001 y ADR-008.
- **Que Auth guarde su propio registro de accesos:** duplica la responsabilidad de Auditoría y obliga a que quien consulte hable con dos servicios.
- **Guardar todo en `audit_records`:** descartado por lo dicho arriba (acceso sin pregunta).
- **Permitir la consulta por usuario a otros roles:** los intentos fallidos revelan qué usuarios existen y cuáles reciben intentos de adivinar contraseñas; se restringe a quien administra.
- **Hacer fallar el login si no se puede publicar:** garantiza que no se pierda ningún acceso, pero convierte una caída del broker en una caída del acceso al sistema.

## Consecuencias

- Si el broker está caído, los intentos de inicio de sesión de ese lapso **se pierden** para la auditoría: no hay reintento (a diferencia del Banco, que desde SCRUM-70 reenvía sus eventos: ADR-021). Se dejó fuera de ese alcance porque perder un registro de acceso no deja inconsistentes a otros servicios; si se quiere cubrir, el mismo diseño se replica en `auth-service`.
- Un nombre de usuario escrito en un intento fallido puede ser cualquier texto; se recorta a 100 caracteres en el evento para que no se pueda inflar la tabla de auditoría.
- `GET /auditoria/preguntas/{id}` sigue abierto a cualquier usuario con token válido (decisión previa, sin cambios aquí); queda como punto a revisar si se quiere endurecer.
- No se verificó el flujo contra un RabbitMQ real en esta iteración; las pruebas cubren el contrato JSON de ambos lados, el adaptador con un publicador en memoria y el consumo mediante el servicio. La verificación de punta a punta queda con la prueba automatizada pendiente (`docs/PENDIENTES.md`, punto 11).

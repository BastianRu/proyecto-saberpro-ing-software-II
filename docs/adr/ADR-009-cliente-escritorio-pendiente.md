# ADR-009: Cliente de escritorio: de banco local a consumidor de los servicios

- **Estado:** Aceptada (parcial: el alcance de la migración es Banco y Revisión; simulacros y reportes quedan pendientes). Reemplaza la limitación temporal registrada el 2026-11-18.
- **Fecha:** 2026-11-18 (limitación original, historial Git: `f70ec09`); 2026-12-06 (migración, SCRUM-68)

## Contexto

El repositorio conservaba `src/` como aplicación JavaFX de la iteración 1. En la migración a microservicios solo el inicio de sesión se conectó a `auth-service`; la gestión de preguntas seguía usando un repositorio SQLite local (`taller2.db`) con su propio pipeline de validación. Eso duplicaba las reglas del Banco y dejaba al cliente sin acceso a la revisión ni al historial reales. Se registró como limitación temporal en `docs/decisiones-iteracion-2.md`, §6.

## Decisión

Migrar el cliente a los servicios sin cambiar su estructura MVC + Observer:

- `IQuestionService` pasa a tener una implementación REST, `RestQuestionService` (Banco para preguntas, estados y estadísticas; Auditoría para el historial). Sigue extendiendo `Subject`, de modo que las vistas observadoras se refrescan igual que antes.
- Se agrega el puerto `IReviewService` con `RestReviewClient` (listar, tomar y dictaminar revisiones) y la pantalla `ReviewView`, visible solo para `REVISOR` y `ADMINISTRADOR`.
- Un `RestJsonClient` común envía el token del usuario en cada petición y traduce los códigos HTTP a excepciones del cliente (422 → `ValidationException` con la lista de errores del servidor; 401 → «inicia sesión de nuevo»; 503 → `ServiceUnavailableException`).
- `CurrentSession` guarda el token al iniciar sesión y se limpia al cerrar sesión.
- Se eliminan del cliente el repositorio SQLite de preguntas, los datos de ejemplo, el pipeline de filtros y `QuestionService`: la validación vive únicamente en `banco-service` (ADR-004).

## Alternativas consideradas

- **Mantener el banco local** (estado anterior): descartada, porque el criterio de SCRUM-68 exige que el cliente deje de usar la base local para las preguntas.
- **Reutilizar el pipeline del Banco como librería compartida en el cliente** para validar antes de enviar: descartada; crea acoplamiento de versiones entre cliente y servicio y no elimina la validación del servidor, que sigue siendo la fuente de verdad.
- **Migrar todas las pantallas a la vez (incluidos simulacros y reportes):** se pospuso para una entrega posterior por tamaño; el contrato del servicio ya existe.

## Consecuencias

- El cliente requiere que los servicios estén arriba; si no, muestra el mensaje del error y sigue funcionando.
- Las llamadas son síncronas en el hilo de JavaFX con tiempo máximo de 5 s: es simple, pero la ventana se congela mientras espera. Pasarlas a tareas en segundo plano queda como mejora.
- El historial llega por eventos de RabbitMQ, así que es consistente a posteriori.
- Las clases de usuario locales (`UserService`, `SQLiteUserRepository`, `DatabaseConnection`) siguen en el código sin uso en el flujo principal; retirarlas es una limpieza pendiente.
- Se retiraron 73 pruebas del código local eliminado y se agregaron 25 contra servidores HTTP falsos (110 en total); la validación de las reglas se prueba ahora en `banco-service`.

# ADR-021: Reenvío de eventos que no se pudieron publicar

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `9140bb4`)

## Contexto

El Banco guarda el cambio en su base de datos y luego publica el evento en RabbitMQ (ADR-001, ADR-008). Si el broker no responde en ese instante, el cambio queda guardado pero el evento se perdía con una advertencia en el log (limitación conocida, regla E-06). Como Revisión y Auditoría dependen de esos eventos, el resultado era una inconsistencia silenciosa: una pregunta pasaba a `PENDIENTE_REVISION` y nadie abría su revisión. SCRUM-70 pide evaluar un mecanismo de reenvío: un evento no publicado se reintenta después, con una prueba de broker caído y luego recuperado.

## Decisión

**Cola persistente de reenvío (store-and-forward) detrás de un Decorator del publicador.**

- `ReliableEventPublisher` implementa el mismo puerto `IEventPublisher` y envuelve al publicador de RabbitMQ (patrón Decorator): `QuestionService` no cambia. Si el broker acepta el evento, sale de inmediato; si falla, el evento se guarda en la tabla `pending_events` de la base del Banco (puerto `IEventOutbox`, adaptador `SQLiteEventOutbox`).
- **Reintento por scheduler.** `OutboxRelayScheduler` llama a `flushPending()` cada `banco.outbox.retry-interval-ms` (5 s por defecto, variable `BANCO_OUTBOX_RETRY_MS`) con `fixedDelay`, de modo que una pasada no se solapa con la anterior. Intervalo fijo, sin retroceso exponencial: con un solo broker y un volumen bajo no aporta.
- **El orden se conserva.** Mientras haya eventos pendientes, los nuevos se encolan detrás en lugar de publicarse directo, y el reenvío se detiene en el primer fallo. Así `BORRADOR→PENDIENTE_REVISION` nunca llega después de `PENDIENTE_REVISION→EN_REVISION`. Publicar y reenviar comparten un cerrojo para que dos hilos no intercalen eventos.
- **Entrega «al menos una vez».** Si el broker acepta un evento pero el proceso cae antes de retirarlo de la cola, se reenvía. Es seguro porque los consumidores ya descartan duplicados por `eventId` (E-04).
- **Sobrevive a un reinicio.** La cola está en SQLite, no en memoria; hay una prueba que cierra la conexión y la reabre sobre el mismo archivo.
- **Sin tope de espera infinito.** `spring.rabbitmq.connection-timeout=5s`: sin él, publicar con el broker inalcanzable podría bloquear la petición HTTP hasta 60 s.

## Alternativas consideradas

- **Outbox transaccional completo** (escribir el evento en la misma transacción que el cambio y publicar siempre desde la cola). Es la solución que no deja ninguna ventana de pérdida, pero exige una transacción que abarque la tabla de preguntas y la de eventos. Con una única conexión SQLite compartida por varios hilos (ADR-002) una transacción abierta incluiría las sentencias de otros hilos, y hacerlo bien obligaría a rediseñar el acceso a datos o a mezclar eventos en el puerto del repositorio. Se descartó por costo frente al beneficio en este alcance.
- **Reintento inmediato en línea (bucle con espera):** bloquea la petición HTTP del usuario mientras el broker está caído.
- **`RetryTemplate` de Spring AMQP:** reintenta durante unos segundos, pero si el broker sigue caído el evento se pierde igual; no persiste nada.
- **Publisher confirms de RabbitMQ:** garantizan que el broker recibió el mensaje, no resuelven el caso en que el broker ni siquiera está alcanzable.
- **Reconciliación periódica** (comparar la base del Banco con la de Auditoría): detecta pérdidas, pero es más compleja y llega tarde.

## Consecuencias

- **Ventana residual de pérdida:** si el proceso cae justo después de guardar el cambio y antes de guardar el evento pendiente (o de publicarlo), el evento se pierde. Es mucho más estrecha que «cualquier caída del broker», y es lo que cerraría un outbox transaccional (queda en `docs/PENDIENTES.md`).
- Mientras el broker esté caído, los consumidores van retrasados (consistencia eventual), pero reciben todo en orden cuando vuelve.
- Un evento que falle siempre (por ejemplo, un mensaje que el broker rechace) bloquearía los que están detrás: el reenvío se detiene en el primer fallo. Cada intento queda contado en `attempts` y el motivo en `last_error`, pero **no hay alerta ni umbral que lo saque de la cola**; se acepta por ahora.
- La cola crece mientras el broker esté caído y se vacía al recuperarse; no hay tope.
- **Alcance:** solo los eventos del Banco. Los eventos de inicio de sesión de Auth (ADR-020) siguen sin reenvío: perderlos no deja inconsistentes a otros servicios, solo deja un hueco en el registro de accesos. Si se quiere cubrirlos, el mismo diseño se replica en `auth-service`.
- La prueba con el broker caído y luego recuperado cubre el publicador y el scheduler dentro de Spring, con el adaptador RabbitMQ real y un `RabbitTemplate` de prueba. No se ejecutó contra un RabbitMQ real.

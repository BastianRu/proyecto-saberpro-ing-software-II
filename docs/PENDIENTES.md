# Pendientes de arquitectura y operación

> Actualizado el 2026-12-06 tras verificar el código de los cinco servicios. Las decisiones que ya están implementadas se retiraron de este listado; las dudas que requieren acuerdo del equipo o del profesor continúan marcadas.

## Resueltos en el código

- Existe `revision-service` (puerto 8083), con base propia, consumidor de `question.state-changed` y flujo parcial de revisión por pares. Reemplaza el servicio de validación independiente sugerido inicialmente como cuarto servicio.
- La validación estructural está embebida como Pipeline de siete filtros en `banco-service`; no hay módulo de producción `validacion-service`.
- `auditoria-service` consume eventos de creación y cambio de estado; Revisión consume eventos de cambio de estado. Se configuran colas durables separadas.

## Pendientes del equipo

1. **Interfaz de escritorio:** el cliente ya usa Auth, Banco, Revisión y Auditoría por REST (ADR-009, SCRUM-68). Falta dar pantalla a simulacros, estadísticas individuales y reportes (`simulacro-service`), pasar las llamadas HTTP fuera del hilo de JavaFX y retirar las clases de usuario locales sin uso (`UserService`, `SQLiteUserRepository`, `DatabaseConnection`).
2. **Entrega fiable de eventos:** el Banco guarda los eventos que el broker no acepta y los reenvía en orden (ADR-021). Queda una ventana estrecha de pérdida si el proceso cae entre guardar el cambio y guardar el evento (cerraría un outbox transaccional), y un evento que falle siempre bloquea los siguientes sin alerta. Los eventos de inicio de sesión de Auth (ADR-020) no tienen reenvío. Evaluar Outbox y recuperación/reconciliación.
3. **Mensajes fallidos:** Revisión y Auditoría reintentan hasta 3 veces y luego descartan sin DLQ (`revision-service/src/main/resources/application.properties`, `auditoria-service/src/main/resources/application.properties`). Definir retención, alerta y recuperación de eventos fallidos.
4. **Persistencia del broker:** Compose no define volumen para datos de RabbitMQ; una cola durable por sí sola no demuestra retención ante reinicio/pérdida del contenedor. Definir persistencia de despliegue y verificarla.
5. **Consistencia del flujo de revisión:** si Banco acepta el cambio y falla la persistencia posterior en `revision.db`, ambos servicios pueden quedar en estados distintos. Definir recuperación/reconciliación.
6. **SQLite y escalabilidad:** las conexiones compartidas y métodos `synchronized` no acreditan despliegue de varias instancias. El equipo decidió mantener SQLite y una sola copia por servicio (ADR-022, 2026-12-06); el camino a PostgreSQL (54–80 h, piloto en Auditoría) queda documentado en `docs/analisis-almacenamiento.md`. Falta confirmar con el profesor que el límite es aceptable.
7. **Gestión del secreto:** el secreto ya no tiene valor por defecto ni está en el repositorio (ADR-018); se entrega por entorno. Falta definir custodia y rotación en cualquier demostración no local.
8. **Alcance HU05:** queda por definir la asignación automática de revisores; el formato de evaluación (HU05.3) está implementado con criterios y escala 1 a 5 por confirmar (ADR-017); ver `docs/decisiones-iteracion-2.md`.
9. **Esquema temporal del token:** el formato de vencimiento ISO-8601 compartido debe seguir siendo interoperable. Acordar el tratamiento de zonas horarias antes de distribuir servicios en entornos heterogéneos.
10. **CI y cobertura:** no se encontró `.github/workflows/` ni configuración de cobertura JaCoCo. Definir automatización y umbral si el curso lo exige.
11. **Prueba de punta a punta:** el script anterior se eliminó por apuntar a `validacion-service`. Falta una prueba automatizada del flujo con los cinco servicios y RabbitMQ; la colección de Postman aún no incluye `simulacro-service`.
12. **Documentación de usuario y prototipos:** confirmar material de usuario y prototipos, que no pueden inferirse del código.

## Pendientes del profesor

- Confirmar cuáles son los «patrones vistos» requeridos para el criterio académico.
- Validar si la arquitectura con SQLite cumple las expectativas del enunciado sobre escalabilidad y motor de base de datos.
- Validar el alcance de HU05 y las estimaciones de esfuerzo propuestas en el MiniQAW.

## Pendientes de Jira

- Adjuntar Product Backlog, Sprint Backlog, Task Board y Burndown Chart; son evidencias del gestor de tareas, no artefactos inferibles desde el repositorio.
- Adjuntar revisión/aprobación de Pull Request, aceptación del Product Owner y captura del entorno de demostración.


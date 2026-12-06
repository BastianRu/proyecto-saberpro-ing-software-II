# ADR-015: Resolución y calificación de simulacros

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `bbf58ab`)

## Contexto

HU06.2 pide que el estudiante resuelva su simulacro dentro de un tiempo máximo, vea el tiempo que le queda y reciba una calificación automática, al enviar o al agotarse el tiempo. Un simulacro calificado no se puede modificar. Tres criterios están marcados «propuesta del equipo: confirmar»: la duración, que las preguntas sin responder cuenten como incorrectas, y qué se muestra al calificar.

## Decisión

**El simulacro pasa a ser un agregado con estado** (`EN_CURSO` y `CALIFICADO`). `Simulacro` protege sus invariantes: solo se responde y se envía mientras está en curso y antes del vencimiento; una pregunta tiene una sola respuesta (responder de nuevo la reemplaza); calificado, queda cerrado. Las reglas viven en el dominio, no en el servicio ni en el controlador.

**El tiempo corre desde la generación.** El vencimiento es `createdAt + timeLimit`: es cuando el estudiante recibe las preguntas. Evita agregar un paso «iniciar» y un estado intermedio. La respuesta de la API incluye `remainingSeconds` y `deadline`.

**Calificación por vencimiento diferida (lazy).** No hay proceso en segundo plano. Cada vez que se carga un simulacro, `SimulacroService` comprueba si venció y, de ser así, lo califica y guarda antes de continuar. La calificación queda con la **hora del vencimiento**, no con la de la consulta, así el resultado es el mismo sin importar cuándo se lea. Una respuesta enviada después del vencimiento se rechaza con 409 y no cuenta.

**Respuestas una a una.** `PUT /simulacros/{id}/respuestas/{preguntaId}` guarda cada respuesta, para que al agotarse el tiempo se califique lo ya respondido y no se pierda todo. `POST /simulacros/{id}/enviar` califica; una pregunta sin responder cuenta como incorrecta.

**Qué se muestra.** En curso, la API no revela la opción correcta ni la justificación. Calificado, devuelve el puntaje (acertadas, total y porcentaje con un decimal) y, por pregunta, la opción marcada, si acertó y cuál era la correcta.

**Quién puede.** Solo el estudiante dueño: otro rol o el dueño distinto reciben 403, sin cambiar datos (SCRUM-60 lo completará para las demás funciones).

**Concurrencia.** Las operaciones de leer y modificar son `synchronized` en el servicio: es una sola instancia con una conexión SQLite compartida (ADR-002), y así dos envíos simultáneos no califican dos veces.

## Alternativas consideradas

- **Paso explícito «iniciar»:** el reloj correría desde que el estudiante empieza de verdad, pero agrega un endpoint y un estado, y el simulacro generado quedaría sin dueño de tiempo hasta entonces.
- **Proceso programado que califique los vencidos:** califica sin que nadie consulte, pero agrega un hilo y depende del reloj del servidor; el resultado ya es idéntico con el enfoque diferido.
- **Enviar todas las respuestas en una sola petición:** más simple, pero si el tiempo se agota antes de enviar, se pierde todo lo respondido.
- **Mantener `Simulacro` como objeto inmutable** y guardar la resolución aparte: separa los datos, pero la regla «calificado no se modifica» quedaría repartida entre dos objetos.

## Consecuencias

Quien muestre una lista de simulacros (HU06.3) o estadísticas (HU07) debe pasar por el servicio para que los vencidos se califiquen antes de contarlos; no debe leer la tabla directamente. La duración sigue siendo provisional (60 minutos por defecto) hasta que el equipo la confirme. El esquema de la base cambió (columnas `status`, `submitted_at` y `selected_index`): si alguien creó `simulacro.db` con la versión anterior, debe borrarla. El puntaje es la cantidad de aciertos y su porcentaje; si el equipo quiere ponderar por dificultad, se agrega en `Score`.

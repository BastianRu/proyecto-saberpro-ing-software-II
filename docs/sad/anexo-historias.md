# Anexo D. Requisitos: historias de usuario y criterios de aceptación

Las historias se presentan con sus criterios de aceptación observables. El Product Backlog y su priorización se mantienen en Jira (enlace en §1.3); esta copia permite revisar el alcance sin depender del acceso al gestor. HU01 a HU04 se conservan de la iteración 2; HU05 se actualizó y HU06 y HU07 son nuevas. Los escenarios de calidad asociados están en §2.2. Donde la historia dice «propuesta del equipo: confirmar», el valor es una propuesta pendiente de validar con el profesor.

## HU01 — Administrar usuarios

**Historia.** Como persona usuaria, quiero registrarme e iniciar sesión para acceder a las funciones que corresponden a mi rol.

**Criterios de aceptación observables**

1. Al registrar un login nuevo con datos válidos, el sistema confirma el alta y la cuenta queda activa.

2. Al intentar registrar un login ya existente, el sistema rechaza el alta sin crear una segunda cuenta.

3. El registro rechaza una contraseña que no alcance seis caracteres o no incluya un dígito, una mayúscula y un carácter especial.

4. La contraseña no aparece en la respuesta de alta ni en el listado de usuarios; se almacena protegida.

5. Al iniciar sesión con credenciales válidas de una cuenta activa, el sistema devuelve una credencial temporal firmada con la que los servicios autorizados aceptan las operaciones permitidas.

6. Una cuenta inactiva o credenciales incorrectas no permiten iniciar sesión y reciben una respuesta de acceso denegado.

## HU02 — Gestionar preguntas

**Historia.** Como autor, quiero crear, consultar, filtrar y corregir preguntas para construir un banco útil para la preparación Saber Pro.

**Criterios de aceptación observables**

1. Un autor o administrador puede registrar una pregunta con sus datos académicos, contexto, pregunta directa y opciones; si es válida, queda guardada en estado Borrador.

2. Al consultar una pregunta existente, el sistema muestra su contenido, respuesta correcta y estado; una pregunta inexistente se informa como no encontrada.

3. La búsqueda puede limitar resultados por estado, dificultad, competencia, tema, subtema o texto, de acuerdo con los filtros solicitados.

4. El autor o administrador puede corregir el contenido mientras la pregunta está en Borrador.

5. Si se intenta modificar el contenido fuera de Borrador, el sistema rechaza la operación y conserva el contenido previamente guardado.

6. Un usuario sin token válido no puede acceder a las operaciones del Banco; una operación de escritura solo la realizan los roles autorizados.

## HU03 — Asegurar calidad de preguntas

**Historia.** Como autor, quiero recibir una explicación cuando una pregunta no cumple las reglas acordadas para corregirla antes de que se incorpore al banco.

**Alcance funcional.** El servicio valida la estructura al crear o modificar una pregunta y devuelve el resultado de validación; no existe un paso de revisión humana para estas reglas.

**Criterios de aceptación observables**

1. El sistema rechaza un contexto ausente o menor de veinte caracteres.

2. El sistema rechaza una pregunta directa que no cumpla el formato acordado: longitud mínima, un único signo de interrogación y signo final de pregunta.

3. El sistema exige cinco opciones de respuesta en total, una correcta y cuatro distractores.

4. El sistema rechaza las expresiones «Todas las anteriores» y «Ninguna de las anteriores» en las opciones.

5. Cada opción debe tener contenido, al menos tres caracteres, iniciar con mayúscula y no duplicar otra opción.

6. El índice de respuesta correcta debe señalar una opción existente y no vacía, sin duplicidad con otra opción.

7. Nombre, justificación, bibliografía, competencia, tema, subtema y dificultad deben estar presentes.

8. Cuando una regla falla, el sistema identifica el problema y no guarda la pregunta como válida; cuando todas se cumplen, permite continuar con la operación solicitada.

## HU04 — Administrar el ciclo de vida

**Historia.** Como autor, revisor o administrador, quiero que cada pregunta avance solo por etapas permitidas y que el historial muestre quién realizó cada cambio.

**Alcance funcional.** Borrador → Pendiente de revisión → En revisión → Aprobada → Publicada → Archivada. También se admiten los retornos y rechazos definidos por el código: Pendiente de revisión puede volver a Borrador; En revisión puede terminar en Aprobada o Rechazada; Rechazada puede volver a Borrador o archivarse; Aprobada puede archivarse. Archivada es terminal.

**Criterios de aceptación observables**

1. Una pregunta nueva comienza en Borrador y el sistema permite únicamente las transiciones definidas para su estado actual.

2. El sistema rechaza una transición no permitida y conserva el estado vigente.

3. Todo cambio de estado efectivo queda registrado con estado anterior, estado nuevo, usuario y fecha, y puede consultarse en Auditoría.

4. Solicitar el estado que la pregunta ya tiene no crea un segundo registro de cambio.

5. Una pregunta archivada no puede reactivarse ni borrarse físicamente.

6. Crear o editar contenido corresponde a Administrador o Autor; cambiar estado corresponde a Administrador, Autor o Revisor, siempre con credencial válida.

## HU05 — Revisión por pares

**Historia.** Como revisor, quiero tomar una revisión y registrar un dictamen para que el Banco avance la pregunta.

**Criterios de aceptación observables**

1. Cuando una pregunta llega a Pendiente de revisión, el servicio de Revisión crea una revisión pendiente a partir del evento recibido.
2. El autor que solicitó la revisión no puede revisar su propia pregunta.
3. Solo un revisor autorizado puede tomar una revisión pendiente; una revisión tomada no puede ser tomada por otro revisor.
4. Al tomarla, el servicio solicita al Banco que avance la pregunta a En revisión; si el Banco no confirma, la revisión no se presenta como tomada.
5. El revisor que tomó la revisión puede emitir un dictamen de aprobación o rechazo; el Banco realiza el cambio de estado.
6. Un rechazo sin observaciones se rechaza.
7. Las entregas repetidas del mismo evento no crean revisiones duplicadas.

**Límite de alcance.** La asignación automática de revisores no está implementada; por eso HU05 sigue considerándose parcial.

## HU05.3 — Diligenciar el formato de evaluación (SCRUM-53)

**Historia.** Como revisor quiero diligenciar un formato de evaluación de la pregunta para fundamentar mi decisión de aprobarla o rechazarla.

**Criterios de aceptación**

1. El formato pide valorar la claridad, la credibilidad de los distractores, la coherencia entre contexto y pregunta, y la corrección conceptual.
2. El revisor valora cada criterio y puede escribir observaciones.
3. No se puede aprobar ni rechazar sin diligenciar el formato.
4. Rechazar exige escribir observaciones.
5. El formato diligenciado queda en el historial de revisiones de la pregunta.

**Estado.** Implementada. La escala (1 a 5) es una decisión del equipo, pues la historia no la fija (ADR-017). El formato es completo por construcción: sin una valoración por criterio no existe el objeto. `GET /revisiones/formato` publica criterios y escala, y el formato viaja en el historial de la pregunta.

## HU06.1 — Generar un simulacro (SCRUM-54)

**Historia.** Como estudiante quiero generar un simulacro eligiendo competencia, tema o nivel de dificultad para practicar con preguntas reales del banco.

**Criterios de aceptación**

1. Solo se usan preguntas publicadas.
2. Las preguntas se eligen al azar.
3. Se puede filtrar por competencia, tema o dificultad, solos o combinados.
4. El estudiante indica cuántas preguntas quiere (propuesta del equipo: confirmar).
5. Si no hay suficientes preguntas publicadas, se informa cuántas hay y no se genera el simulacro (el servicio responde 422 con la cantidad pedida y la disponible).
6. Una pregunta no se repite dentro del mismo simulacro (propuesta del equipo: confirmar).

**Estado.** Implementada con Strategy (criterio de selección) y Builder (ADR-014). Endpoint: `POST /simulacros`.

## HU06.2 — Resolver un simulacro con tiempo máximo y calificación automática (SCRUM-55)

**Historia.** Como estudiante quiero resolver mi simulacro dentro de un tiempo máximo y recibir mi calificación al terminar para saber cómo voy.

**Criterios de aceptación**

1. Cada simulacro tiene un tiempo máximo; su duración la define el equipo (propuesta del equipo: 60 minutos, configurable con `SIMULACRO_TIME_LIMIT_MINUTES`).
2. Mientras se resuelve, se ve el tiempo que queda.
3. Al enviar las respuestas, o al agotarse el tiempo, el sistema califica automáticamente.
4. Las preguntas sin responder cuentan como incorrectas (propuesta del equipo: confirmar).
5. Se muestra el puntaje y cuáles preguntas se acertaron y cuáles no.
6. Un simulacro ya calificado no se puede modificar.

**Estado.** Implementada (ADR-015). Endpoints: `PUT /simulacros/{id}/respuestas/{pregunta}` y `POST /simulacros/{id}/enviar`. No hay proceso en segundo plano: un simulacro vencido se califica al abrirlo, con la hora del vencimiento.

## HU06.3 — Consultar el historial de simulacros (SCRUM-56)

**Historia.** Como estudiante quiero consultar el historial de los simulacros que he realizado para revisar mi evolución.

**Criterios de aceptación**

1. Se listan mis simulacros con fecha, filtros usados y puntaje.
2. Solo veo mis propios simulacros.
3. Puedo abrir un simulacro para ver su detalle.

**Estado.** Implementada (ADR-016). Endpoints: `GET /simulacros` y `GET /simulacros/{id}`.

## HU07.1 — Ver mis estadísticas individuales (SCRUM-57)

**Historia.** Como estudiante quiero ver mis estadísticas individuales para conocer mi desempeño general.

**Criterios de aceptación**

1. Se muestra cuántos simulacros he hecho y mi puntaje promedio.
2. Se muestra cómo ha cambiado mi puntaje a lo largo del tiempo.
3. Solo veo mis propias estadísticas.

**Estado.** Implementada. Endpoint: `GET /estadisticas/mias`.

## HU07.2 — Conocer mis fortalezas y debilidades por competencia (SCRUM-58)

**Historia.** Como estudiante quiero saber en qué competencias voy mejor y en cuáles peor para enfocar mi estudio.

**Criterios de aceptación**

1. Se muestra el porcentaje de aciertos por competencia.
2. Se destacan la competencia con mejor resultado y la de peor resultado.
3. Una competencia solo se evalúa si el estudiante tiene un mínimo de preguntas respondidas (propuesta del equipo: 5, configurable con `SIMULACRO_MIN_ANSWERED`).

**Estado.** Implementada. Endpoints: `GET /estadisticas/mias/competencias` y, como extensión, `GET /estadisticas/mias/desglose?por=competencia|tema|dificultad` (Template Method, ADR-019).

## HU07.3 — Reportes para docentes y coordinadores (SCRUM-59)

**Historia.** Como docente quiero consultar reportes del desempeño de los estudiantes para apoyar el mejoramiento académico.

**Criterios de aceptación**

1. El docente y el administrador pueden consultar los resultados por estudiante y por competencia.
2. Los estudiantes no pueden ver los resultados de otras personas.
3. El reporte muestra puntaje promedio y fortalezas y debilidades por competencia.

**Nota.** El enunciado menciona «coordinadores», pero ese rol no existe entre los cinco roles. Propuesta del equipo: lo cubren docente y administrador (confirmar con el profesor).

**Estado.** Implementada (ADR-016). Endpoints: `GET /reportes/estudiantes`, `GET /reportes/estudiantes/{login}` y `GET /reportes/competencias`.

## Acceso por rol en las funciones nuevas (SCRUM-60)

**Historia.** Como administrador quiero que cada rol use únicamente las funciones que le corresponden para proteger la información del sistema.

**Criterios de aceptación**

1. Sin haber iniciado sesión, ninguna función responde con acceso denegado.
2. Los estudiantes generan y ven sus propios simulacros y estadísticas.
3. Los docentes y el administrador ven los reportes.
4. Los autores y revisores no ven los resultados de los estudiantes (propuesta del equipo: confirmar).
5. Un intento no permitido queda rechazado y no cambia ningún dato.

**Estado.** Implementada y probada con una matriz de los cinco roles y sin token sobre todos los endpoints (`AccessControlTest`).

**Fuente de verificación.** Los criterios resumen el comportamiento comprobado en los controladores, servicios y pruebas automatizadas de los cinco módulos; las reglas detalladas están en `RULES.md`. La conformidad formal del Product Owner es evidencia de gestión y no se infiere del código.

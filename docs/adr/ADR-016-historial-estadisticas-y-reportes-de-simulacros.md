# ADR-016: Historial, estadísticas y reportes de simulacros

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `c784a0e`)

## Contexto

HU06.3 pide el historial de simulacros del estudiante. HU07.1 y HU07.2 piden sus estadísticas (cantidad, promedio, evolución) y sus fortalezas y debilidades por competencia. HU07.3 pide reportes por estudiante y por competencia para docentes y administradores. SCRUM-60 exige que cada rol acceda solo a lo que le corresponde. Dos criterios están marcados «propuesta del equipo: confirmar»: el mínimo de preguntas respondidas para evaluar una competencia y quién cubre al «coordinador».

## Decisión

**Todo vive en `simulacro-service`.** Los resultados salen de los simulacros calificados, que este servicio ya guarda con la copia de cada pregunta (incluida su competencia). Un servicio de reportes aparte tendría que replicar esos datos o consultarlos por red sin ganar nada.

**El cálculo es una función pura del dominio** (`Performance.of(simulacros, minAnswered)`). Estadísticas propias, detalle por estudiante y reporte por competencia usan el mismo cálculo; solo cambia el conjunto de simulacros que se le entrega (los de uno, los de todos). No hay lógica duplicada entre el estudiante y el docente.

**Qué cuenta.** Solo los simulacros calificados. El promedio es el de los porcentajes de cada simulacro (cada uno pesa igual sin importar su tamaño), redondeado una sola vez al final. La evolución va en orden cronológico de calificación.

**Competencias.** El porcentaje es acertadas sobre **presentadas**, no sobre respondidas, para ser coherente con la calificación (una pregunta sin responder cuenta como incorrecta, ADR-015). El mínimo se exige sobre **respondidas**, como dice el criterio: así una competencia con todas las preguntas en blanco no se evalúa con evidencia nula. Una competencia por debajo del mínimo se informa (`evaluated=false`) pero sin porcentaje. La mejor y la peor se destacan solo si hay al menos dos competencias evaluadas con porcentajes distintos; un empate se resuelve alfabéticamente. El mínimo es `simulacro.performance.min-answered` (`SIMULACRO_MIN_ANSWERED`, **5 por defecto, provisional**, por confirmar).

**Los reportes no escriben.** Un simulacro vencido sin enviar cuenta como calificado con la hora del vencimiento (ADR-015), pero en historial, estadísticas y reportes ese cierre se hace en memoria y no se guarda. El resultado es el mismo que tendrá al abrirse, y así un reporte nunca modifica datos ni compite con un estudiante que está resolviendo (por eso no necesita el `synchronized` de los casos de uso que sí escriben).

**Puertos y roles.** `ISimulacroService` gana `history`. El seguimiento es un puerto aparte, `IPerformanceService` (segregación de interfaces), porque lo usan otros roles y es de solo lectura. Estudiante: historial y estadísticas propias. Docente y administrador: reportes. Autor y revisor: ninguna de estas funciones. El «coordinador» del enunciado no existe entre los cinco roles; lo cubren docente y administrador, como propone la historia (**por confirmar con el profesor**).

**Qué se rechaza y cómo.** Sin token válido, 401 (filtro). Con token pero rol no permitido, o un simulacro ajeno, 403 antes de leer o modificar nada. `AccessControlTest` recorre cada endpoint con los cinco roles y sin token, y comprueba además que los intentos rechazados no cambian ningún dato.

## Alternativas consideradas

- **Servicio de reportes separado:** aísla la lectura pero obliga a replicar simulacros o a exponer un endpoint interno; excesivo para el tamaño actual.
- **Calcular en SQL (`GROUP BY`):** más rápido con muchos datos, pero reparte las reglas entre la base y el código y las hace difíciles de probar sin base de datos.
- **Guardar cada cierre por vencimiento al listar:** deja el estado más al día, pero convierte una consulta de un docente en una escritura sobre simulacros de otros.
- **Porcentaje sobre respondidas:** premia dejar preguntas en blanco y contradice la calificación del simulacro.

## Consecuencias

- Listar y reportar carga cada simulacro con varias consultas (SQLite local); si el volumen crece, habrá que consultar en bloque o precalcular.
- Mientras el equipo no confirme el mínimo, los resultados por competencia pueden cambiar al ajustarlo.
- Todo endpoint nuevo debe declararse en `AccessControlTest`; si no, no queda cubierto.

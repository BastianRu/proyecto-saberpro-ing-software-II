# ADR-014: Servicio de simulacros con Strategy y Builder

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `b8ec614`)

## Contexto

La iteración 3 agrega la generación de simulacros (HU06.1): el estudiante pide una cantidad de preguntas, opcionalmente filtradas por competencia, tema o dificultad, y el sistema las elige al azar entre las publicadas, sin repetir. Ningún servicio existente maneja simulacros ni datos de estudiantes, y el Banco es el dueño de las preguntas y de su ciclo de vida (ADR-001, ADR-002). Las issues de Jira SCRUM-64 y SCRUM-65 piden además aplicar Strategy para la selección y Builder para el armado.

## Decisión

Crear `simulacro-service` (puerto 8085, base propia `simulacro.db`) con la estructura de puertos y adaptadores del ADR-013:

- **Dominio:** `Simulacro` (agregado siempre válido; su estado de resolución se decide en el ADR-015), `ExamQuestion` (copia de la pregunta), `SimulacroFilter`, los criterios de selección y `SimulacroBuilder`.
- **Aplicación:** `SimulacroService` implementa el puerto de entrada `ISimulacroService` y usa los puertos de salida `IQuestionBankClient` e `ISimulacroRepository`.
- **Adaptadores:** REST y filtro de token (entrada); cliente HTTP del Banco y SQLite (salida).

**Strategy (GoF).** `SelectionCriterion` es la estrategia; `CompetenceCriterion`, `TopicCriterion` y `DifficultyCriterion` son las implementaciones. `SimulacroBuilder` es el contexto: aplica todos los criterios sin saber cuáles son. Un criterio nuevo es una clase nueva; el armado no cambia (se comprueba en `SimulacroBuilderTest.unCriterioNuevoSeEnchufaSinCambiarElBuilder`).

**Builder (GoF).** `SimulacroBuilder` reúne estudiante, filtros, cantidad, tiempo máximo y fecha, y solo entrega el `Simulacro` si está completo y es válido. `ensureComplete()` permite validar antes de llamar al Banco.

**Datos.** El simulacro guarda una copia de cada pregunta, con su opción correcta, para que su calificación posterior no dependa de cambios en el Banco. Mientras el simulacro está en curso, la respuesta al estudiante no incluye la opción correcta ni la justificación.

**Regla de dependencia.** `HexagonalDependencyRuleTest` falla si el dominio o la aplicación importan Spring, JDBC, Jackson, HTTP o un adaptador; resuelve la prueba de arquitectura que el ADR-013 dejó pendiente, para este servicio.

## Alternativas consideradas

- **Dentro de `banco-service`:** menos archivos y acceso directo a las preguntas, pero el Banco pasaría a guardar datos de estudiantes y mezclaría dos responsabilidades.
- **Continuar la rama `ddd-hexagonal-simulacros` (Taller 11):** trabaja sobre el banco monolítico del Taller 10 con JPA y H2, y presenta quizzes armados por un docente; no genera simulacros al azar con filtros ni usa los servicios actuales. Se toma como referencia de estructura y reglas, no como base.
- **Filtrar solo en el Banco, o solo en el dominio:** el filtro viaja al Banco para no traer todas las preguntas, y el dominio lo vuelve a aplicar, de modo que la regla no dependa de un servicio externo.

## Consecuencias

El Banco se consulta por REST de forma síncrona: si no responde, no se pueden generar simulacros (503). Se agrega un quinto servicio y su contenedor. El verificador de tokens se copia por cuarta vez, igual que en los otros servicios; compartirlo queda como mejora. El tiempo máximo (`simulacro.time-limit-minutes`, 60 por defecto) es un valor provisional hasta que el equipo confirme la duración (HU06.2). Los dos criterios marcados «confirmar» en HU06.1 (el estudiante elige la cantidad y las preguntas no se repiten) se aplican como propuesta. Resolver y calificar el simulacro (HU06.2) se decide en el ADR-015; consultar el historial (HU06.3) queda para otra historia.

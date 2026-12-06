# ADR-019: Template Method para desglosar resultados

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `2eabd43`)

## Contexto

SCRUM-66 pide aplicar Template Method para compartir los pasos comunes de calificación y estadísticas y dejar variar solo el cálculo específico; añade que, si el diseño justifica otro patrón, se reemplace. Al implementar HU07.2 y HU07.3 (ADR-016), el desglose de desempeño por competencia quedó en un método de `Performance`. Las preguntas ya tienen otras dos dimensiones por las que un estudiante querría ver su desempeño (tema y dificultad, las mismas del filtro del simulacro, ADR-014), y repetir ese método por cada una duplicaría el algoritmo.

## Decisión

`ResultBreakdown` es la clase abstracta del patrón. Su método plantilla `breakdown(simulacros, minAnswered)` es `final` y fija el algoritmo: (1) quedarse con los simulacros calificados, (2) contar por grupo preguntas presentadas, respondidas y acertadas (lo no respondido cuenta como incorrecto), (3) evaluar cada grupo solo si alcanza el mínimo de respondidas, (4) destacar el mejor y el peor grupo evaluados si hay al menos dos con porcentajes distintos. El único paso que varía es abstracto: `groupOf(simulacro, pregunta)`, que dice a qué grupo pertenece una pregunta.

Variantes: `CompetenceBreakdown`, `TopicBreakdown` y `DifficultyBreakdown`. `BreakdownDimension` es la fábrica que elige la variante a partir de lo que pide el cliente (`competencia`, `tema` o `dificultad`), de modo que ni el servicio ni el controlador conocen las subclases. `Performance` delega en `CompetenceBreakdown` el cálculo por competencia, así que HU07.2 y HU07.3 usan exactamente el mismo código que el desglose nuevo `GET /estadisticas/mias/desglose?por=...`.

## Alternativas consideradas

- **Aplicarlo a «calificar» y «estadísticas» como pide la historia, con un método plantilla para cada variante de reporte (estudiante, docente, competencia):** esas variantes difieren solo en **qué simulacros** se procesan, que ya se resuelve pasando otra colección a la misma función; heredar para eso sería artificial. Se aplicó el patrón donde sí cambia un paso del algoritmo.
- **Strategy (composición) en lugar de herencia:** también serviría, y es preferible si varios pasos del algoritmo empezaran a variar a la vez. Con una sola variación y un algoritmo estable, el método plantilla es más directo y deja el orden de los pasos fuera del alcance de las variantes.
- **Un método con `switch` por dimensión:** simple, pero agregar una dimensión obliga a editar el algoritmo; con el patrón se agrega una clase.

## Consecuencias

- Una dimensión nueva es una subclase de dos métodos más una constante en `BreakdownDimension`; no se toca el algoritmo.
- Los pasos comunes tienen una sola implementación y se prueban una vez; cada variante se prueba solo en lo que la distingue (`ResultBreakdownTest`), y una prueba verifica que `breakdown` es `final`.
- El nombre del grupo mostrado es el primero que se vio y el agrupamiento ignora mayúsculas y espacios en los extremos.
- Quedan expuestas tres dimensiones por la API aunque solo la de competencia la pide una historia; tema y dificultad son la prueba de que el patrón admite variantes.

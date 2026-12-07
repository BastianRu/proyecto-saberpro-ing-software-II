# Patrones de diseño aplicados en la iteración 3

Ficha de cada patrón GoF nuevo: el problema que resuelve, la solución, las clases y las pruebas. La decisión de cada uno está registrada como ADR. Rutas relativas a `simulacro-service/src/main/java/com/unicauca/lisw2t2g08/simulacro/` (código) y `simulacro-service/src/test/java/com/unicauca/lisw2t2g08/simulacro/` (pruebas).

| Patrón | Dónde | ADR |
|---|---|---|
| Strategy | Criterios de selección de preguntas del simulacro | [ADR-014](adr/ADR-014-simulacro-service-strategy-builder.md) |
| Builder | Armado del simulacro | [ADR-014](adr/ADR-014-simulacro-service-strategy-builder.md) |
| Template Method | Desglose de resultados por competencia, tema o dificultad | [ADR-019](adr/ADR-019-template-method-desglose-de-resultados.md) |

---

## Strategy: criterios de selección de preguntas (SCRUM-64)

**Problema.** El estudiante puede pedir un simulacro filtrado por competencia, por tema, por dificultad o por cualquier combinación. Escribir esas reglas como `if` dentro del armado del simulacro obliga a modificarlo cada vez que aparece un criterio nuevo.

**Solución.** Cada criterio es una pieza intercambiable que responde una sola pregunta: ¿esta pregunta cumple? El armado del simulacro (el contexto) aplica todos los criterios que recibe sin saber cuáles son.

| Papel | Clase |
|---|---|
| Estrategia | `domain/SelectionCriterion` (`boolean matches(ExamQuestion)`) |
| Estrategias concretas | `domain/CompetenceCriterion`, `domain/TopicCriterion`, `domain/DifficultyCriterion` |
| Contexto | `domain/SimulacroBuilder` (`withFilter`, `withCriterion`) |

**Cómo se agrega un criterio.** Una clase nueva que implementa `SelectionCriterion`; `SimulacroBuilder` no cambia.

**Pruebas.** `domain/SelectionCriterionTest` (un caso por criterio y la combinación); `domain/SimulacroBuilderTest` (el armado con criterios).

---

## Builder: armado del simulacro (SCRUM-65)

**Problema.** Un simulacro necesita estudiante, filtros, cantidad, tiempo máximo y fecha de generación, más la selección al azar sin repetir. Un constructor con todos esos parámetros permite objetos a medio armar o inválidos.

**Solución.** Se arma paso a paso y solo se entrega el `Simulacro` si está completo y es válido; `ensureComplete()` permite validar antes de llamar al Banco.

| Papel | Clase |
|---|---|
| Builder | `domain/SimulacroBuilder` (`forStudent`, `withFilter`, `withQuantity`, `withTimeLimit`, `createdAt`, `build`) |
| Producto | `domain/Simulacro` (su constructor valida sus invariantes) |
| Errores | `IllegalArgumentException` (solicitud incompleta o inválida), `domain/InsufficientQuestionsException` (pocas preguntas) |

**Pruebas.** `domain/SimulacroBuilderTest`: armado correcto, cada caso inválido (sin estudiante, cantidad cero o negativa, tiempo no positivo, pocas preguntas), selección sin repetir y con semilla fija.

---

## Template Method: desglose de resultados (SCRUM-66)

**Problema.** Los resultados de un estudiante se pueden mirar por competencia, por tema o por dificultad. El cálculo es el mismo (contar presentadas, respondidas y acertadas, aplicar el mínimo, destacar mejor y peor) y solo cambia por qué se agrupa. Repetirlo por dimensión duplica reglas que deben ser idénticas.

**Solución.** Un método plantilla `final` fija el algoritmo; las subclases solo implementan el paso que varía.

| Papel | Clase |
|---|---|
| Clase abstracta y método plantilla | `domain/ResultBreakdown` (`breakdown`, `final`) |
| Paso variable | `groupOf(simulacro, pregunta)` y `dimension()` |
| Variantes | `domain/CompetenceBreakdown`, `domain/TopicBreakdown`, `domain/DifficultyBreakdown` |
| Selección de variante | `domain/BreakdownDimension` (fábrica) |
| Resultado | `domain/Breakdown`, `domain/GroupPerformance` |

**Pruebas.** `domain/ResultBreakdownTest`: cada variante agrupa por lo suyo; los pasos comunes valen para cualquiera (solo calificados, mínimo de respondidas, mejor y peor, sin responder como incorrecto); el método plantilla es `final`; una variante nueva (por estudiante) solo necesita `groupOf`.

---

## Otros patrones del sistema (iteraciones anteriores)

| Patrón | ADR |
|---|---|
| State (estados de la pregunta) | [ADR-006](adr/ADR-006-state-jerarquia.md) |
| Pipeline de filtros (validación estructural) | [ADR-007](adr/ADR-007-pipeline-filtros.md) |
| Strategy (autorización de cambios de estado por rol) | [ADR-010](adr/ADR-010-autorizacion-transiciones-por-rol.md) |
| Puertos y adaptadores (arquitectura hexagonal) | [ADR-013](adr/ADR-013-puertos-adaptadores-banco.md) |
| API Gateway con canje de token (borde) | [ADR-024](adr/ADR-024-api-gateway.md) |
| Proveedor de identidad externo con OIDC | [ADR-023](adr/ADR-023-keycloak-proveedor-identidad.md) |

## Pendiente

El SAD de la iteración 3 (`entregables/sprint-3/SAD_Banco_Preguntas_Iteracion3.pdf`, §6.5) referencia estos patrones y cita este documento y los ADR-010, ADR-014, ADR-019 y ADR-021.

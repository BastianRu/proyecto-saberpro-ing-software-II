# ADR-017: Formato de evaluación en la revisión por pares

- **Estado:** Propuesta
- **Fecha:** 2026-12-06 (historial Git: `1da30fd`)

## Contexto

HU05.3 pide que el revisor diligencie un formato de evaluación para fundamentar su decisión: valorar claridad, credibilidad de los distractores, coherencia entre contexto y pregunta y corrección conceptual, con observaciones opcionales; no se puede aprobar ni rechazar sin diligenciarlo; rechazar exige observaciones; y el formato queda en el historial de revisiones de la pregunta. La historia dice que el equipo puede ajustar los criterios, y no fija la escala de valoración. En la iteración 2 el formato se dejó fuera de alcance (`docs/decisiones-iteracion-2.md`).

## Decisión

**El formato es un valor del dominio, completo por construcción.** `EvaluationForm` es una lista de `CriterionRating` (criterio, valoración, observación opcional) que solo se puede construir con **exactamente una valoración por criterio**: falta uno, se repite uno o la valoración está fuera de escala y no existe el objeto. Así `Review` y el servicio reciben un formato ya válido y no repiten la comprobación.

**Criterios como `enum`.** `EvaluationCriterion` tiene los cuatro del enunciado (`CLARIDAD`, `DISTRACTORES`, `COHERENCIA`, `CORRECCION_CONCEPTUAL`). Ajustarlos es agregar o quitar una constante; el formato exige valorar justo los que existan.

**Escala de 1 a 5** (1 deficiente, 5 excelente). La historia no define escala; se eligió una numérica porque permite promediar o comparar más adelante, y es un solo par de constantes (`CriterionRating.MIN` y `MAX`) si el equipo prefiere otra.

**No se dictamina sin formato.** `Review.complete` exige el formato y lo valida junto con las demás reglas del dictamen, **antes** de llamar al Banco (mismo orden que ya seguía el servicio: reglas locales, Banco, persistencia). Sin formato completo responde `400` y la pregunta no cambia de estado en el Banco. Rechazar sigue exigiendo observaciones generales; el formato no las sustituye.

**Va dentro de `POST /revisiones/{id}/dictamen`**, no en un endpoint aparte. Guardarlo antes y dictaminar después dejaría formatos huérfanos y habría que sincronizar dos pasos; en una sola petición el formato y el dictamen se aceptan o se rechazan juntos.

**Persistencia.** Tabla `review_evaluations` (una fila por criterio, clave `review_id + criterion`), sin tocar la tabla `reviews`: la base existente solo gana una tabla. `update` pasó a ser transaccional, así que el cambio de estado de la revisión y su formato se guardan juntos o no se guarda nada. Las revisiones completadas antes de HU05.3 no tienen filas y se leen con `evaluation` ausente.

**Historial.** `ReviewResponse` incluye `evaluation` (criterio, descripción, valoración y observación si hay), por lo que `GET /revisiones/preguntas/{id}` ya lo entrega como parte del historial. `GET /revisiones/formato` publica criterios y escala para que un cliente arme el formulario sin tenerlos escritos.

## Alternativas consideradas

- **Endpoint separado para guardar el formato** y dictaminar después: dos pasos que pueden quedar a medias.
- **Una columna JSON en `reviews`:** evita la tabla nueva, pero impide consultar o agregar por criterio (por ejemplo, promedios por criterio para mejorar las preguntas).
- **Escala cualitativa (cumple, parcial, no cumple):** más fácil de explicar, pero no se puede promediar.
- **Exigir coherencia entre valoraciones y dictamen** (por ejemplo, no aprobar con un 1): no lo pide la historia y quitaría criterio al revisor.

## Consecuencias

- Cambia el contrato de `POST /revisiones/{id}/dictamen`: ahora requiere `evaluation`. El único consumidor del repositorio es la pantalla de revisión del cliente de escritorio (ADR-009), que arma el formulario con `GET /revisiones/formato` y ya envía `evaluation`, así que no se rompe.
- Si el equipo cambia el conjunto de criterios, los formatos ya guardados con el conjunto anterior no se podrán leer. Hay que decidirlo antes de usar el servicio con datos reales, o migrar los existentes.
- La escala y los criterios quedan **por confirmar** con el equipo y el profesor (la historia lo deja abierto).

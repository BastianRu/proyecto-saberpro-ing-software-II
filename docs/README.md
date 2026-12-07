# Documentación del proyecto

## Entrega

- `entregables/sprint-3/SAD_Banco_Preguntas_Iteracion3.pdf` y `.docx`: **SAD vigente** (iteración 3: cinco servicios, Keycloak y API Gateway).
- `docs/sad/`: fuente del SAD (`SAD.md` y `anexo-historias.md`). Se genera con `python3 scripts/generar-sad.py`, que inserta la tabla de ADR y los escenarios de calidad desde sus fuentes.
- `docs/escenarios-de-calidad.md`: escenarios de calidad (propuesta pendiente de validar).
- `docs/historico/` y `entregables/historico/`: documentos de iteraciones anteriores. **Ya no describen la arquitectura vigente.**

## Documentación técnica

- `docs/decisiones-iteracion-2.md`: alcance, contratos, decisiones y límites de la iteración 2.
- `docs/adr/`: decisiones arquitectónicas individuales.
- `docs/diagramas/`: diagramas C4, UML y de estados como código PlantUML, con su PNG generado y las instrucciones para regenerarlo (`docs/diagramas/README.md`).
- `docs/EJECUCION.md`: cómo iniciar el broker, Keycloak, el gateway y los cinco servicios.
- `docs/patrones.md`: patrones de diseño aplicados y dónde están.
- `docs/analisis-almacenamiento.md`: análisis del almacenamiento para ejecutar varias copias de un servicio, con esfuerzo por servicio.
- `docs/ESTANDAR_CODIFICACION.md`: convenciones observadas en el código.
- `docs/SPRINT2.md`: objetivo y Definition of Done del Sprint 2.
- `docs/CUMPLIMIENTO_SPRINT2.md`: matriz de cumplimiento con evidencia en código.
- `docs/PENDIENTES.md`: límites técnicos y tareas de arquitectura aún abiertas.
- `docs/MiniQAW_Banco_Preguntas_Saber_Pro_v2.xlsx`: estimación de esfuerzo para revisión.

## Documentos de iteraciones anteriores

- `docs/historico/Documento_Arquitectura_Banco_Preguntas_Saber_Pro.pdf` y `docs/historico/Decisiones_Tecnicas_Banco_Preguntas_Saber_Pro.pdf`: iteración 1 (monolito JavaFX en `src/`).
- `entregables/historico/sprint-2/`: SAD de la iteración 2 (cuatro servicios).
- `docs/historico/latex-sad/`: borradores LaTeX de la iteración 2, no entregables.
- `docs/MiniQAW_Banco_Preguntas_Saber_Pro.xlsx`: estimación de la iteración 1.

Se conservan como antecedente y trazabilidad (los ADR los citan); no describen la arquitectura vigente. Cada carpeta `historico/` tiene su `README.md`.

# Entregables — Sprint 3

Documento de arquitectura de la tercera iteración (versión 0.3.0, 6 de diciembre de 2026).

| Archivo | Uso |
|---|---|
| `SAD_Banco_Preguntas_Iteracion3.pdf` | **Documento para entregar.** |
| `SAD_Banco_Preguntas_Iteracion3.docx` | Versión editable del mismo documento. |

El SAD no se edita aquí: se genera desde `docs/sad/SAD.md` y `docs/sad/anexo-historias.md`. La tabla de ADR sale de `docs/adr/README.md` y los escenarios de calidad de `docs/escenarios-de-calidad.md`, y las figuras de `docs/diagramas/`. Para regenerarlo (requiere `pandoc`, LibreOffice y `pdftotext`):

```bash
python3 scripts/generar-sad.py
```

El script calcula la tabla de contenido con los números de página reales del PDF y falla si no encuentra un título o una figura, o si alguna herramienta falta.

Los valores de los escenarios de calidad (personas-hora y minutos) son una propuesta del equipo, pendiente de validar con el profesor. El SAD de la iteración 2 está en `entregables/historico/sprint-2/`.

Los accesos al gestor de trabajo y al repositorio se proporcionan por separado; no se incluyen credenciales en el repositorio.

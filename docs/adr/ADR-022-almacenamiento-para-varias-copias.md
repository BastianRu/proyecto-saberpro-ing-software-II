# ADR-022: Almacenamiento para ejecutar varias copias de un servicio

- **Estado:** Aceptada: se mantiene SQLite (opción A); el camino a PostgreSQL queda documentado y no adoptado
- **Fecha:** 2026-12-06 (propuesta: historial Git `10408b3`; decisión del equipo el mismo día)

## Contexto

Cada servicio usa SQLite con una única conexión por proceso y `synchronized` (ADR-002), por lo que no admite varias copias en paralelo. SCRUM-71 pide un análisis con el esfuerzo por servicio y, si se decide, un piloto con dos copias. El análisis completo, con las mediciones del código y la tabla de esfuerzo, está en `docs/analisis-almacenamiento.md`.

Hallazgo principal: cambiar de motor no basta. Varias invariantes de negocio dependen de `synchronized` (numeración de preguntas del Banco, `take` y `submitVerdict` de Revisión, `submit` de Simulacro) y ese cerrojo no excluye a procesos distintos.

## Decisión

**Mantener SQLite (opción A)** y operar cada servicio con **una sola copia**. No se migra a PostgreSQL ni se hace el piloto con dos copias. La limitación queda aceptada de forma explícita: este sistema no admite ejecutar varias copias de un mismo servicio, y no se afirma escalado horizontal.

Por qué: la migración cuesta de 54 a 80 horas, exige un contenedor de base de datos y reescribir las invariantes que hoy protege `synchronized`, y el alcance del sprint no la incluye. El análisis (`docs/analisis-almacenamiento.md`) queda como camino documentado si el requisito cambia.

### Camino futuro (no adoptado)

- Adoptar PostgreSQL conservando el adaptador SQLite y eligiendo por configuración.
- Pasar a la base de datos las invariantes que hoy protege `synchronized`: secuencia para los ids del Banco, actualizaciones condicionales (`WHERE status = …`) en Revisión y Simulacro, unicidad traducida a error de negocio en Auth y `SKIP LOCKED` para el reenvío de eventos del Banco.
- Piloto en `auditoria-service` con dos copias (16–24 h).

## Alternativas consideradas

- **Mantener SQLite (A):** costo cero. **Elegida.** Queda por confirmar con el profesor que la limitación es aceptable frente al enunciado.
- **SQLite compartido en modo WAL (B):** barato, pero solo sirve en un mismo host y no resuelve la concurrencia de la aplicación.
- **MariaDB (D):** equivalente a PostgreSQL; elegible si el enunciado la exige.
- **Cambiar el motor sin tocar `synchronized`:** descartado; dejaría condiciones de carrera que solo aparecen con dos procesos.

## Consecuencias

- Cada servicio corre en una sola copia con su archivo SQLite; no hay escalado horizontal ni se puede demostrar el requisito de varias instancias.
- Las pruebas y Docker Compose siguen igual: no se agrega contenedor de base de datos ni herramienta de migraciones.
- El riesgo R2 del SAD pasa a «aceptado»; los escenarios de calidad QS14 quedan como no cumplidos por decisión.
- Si el profesor exige varias copias, se retoma el camino futuro de arriba (54–80 h) con el piloto en Auditoría.

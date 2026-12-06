# ADR-022: Almacenamiento para ejecutar varias copias de un servicio

- **Estado:** Propuesta (pendiente de decisión del equipo)
- **Fecha:** 2026-12-06 (historial Git: `10408b3`)

## Contexto

Cada servicio usa SQLite con una única conexión por proceso y `synchronized` (ADR-002), por lo que no admite varias copias en paralelo. SCRUM-71 pide un análisis con el esfuerzo por servicio y, si se decide, un piloto con dos copias. El análisis completo, con las mediciones del código y la tabla de esfuerzo, está en `docs/analisis-almacenamiento.md`.

Hallazgo principal: cambiar de motor no basta. Varias invariantes de negocio dependen de `synchronized` (numeración de preguntas del Banco, `take` y `submitVerdict` de Revisión, `submit` de Simulacro) y ese cerrojo no excluye a procesos distintos.

## Decisión propuesta

- Adoptar **PostgreSQL** como almacenamiento para varias copias, **conservando** el adaptador SQLite y eligiendo por configuración, de modo que las pruebas actuales sigan corriendo sin Docker.
- Las invariantes que hoy protege `synchronized` pasan a la base de datos: secuencia para los ids del Banco, actualizaciones condicionales (`WHERE status = …`) en Revisión y Simulacro, restricción de unicidad traducida a error de negocio en Auth, y `SKIP LOCKED` para el reenvío de eventos del Banco.
- **Piloto: `auditoria-service` con dos copias**, por ser idempotente en la base y sin cambios de lógica; estimado en 16–24 h e incluye la infraestructura común reutilizable.
- Esfuerzo total estimado de migrar los cinco servicios: **54–80 h**.

## Alternativas consideradas

- **Mantener SQLite (A):** costo cero; solo válida si el profesor acepta la limitación ya registrada.
- **SQLite compartido en modo WAL (B):** barato, pero solo sirve en un mismo host y no resuelve la concurrencia de la aplicación.
- **MariaDB (D):** equivalente a PostgreSQL; elegible si el enunciado la exige.
- **Cambiar el motor sin tocar `synchronized`:** descartado; dejaría condiciones de carrera que solo aparecen con dos procesos.

## Consecuencias

- Si se aprueba, se añade un contenedor de base de datos con credenciales gestionadas según ADR-018 y se vuelve necesaria una herramienta de migraciones.
- El piloto necesita el daemon de Docker, que está desactivado a propósito; se arranca solo mientras se prueba.
- Si no se aprueba, la limitación sigue vigente y debe quedar aceptada de forma explícita en el SAD.

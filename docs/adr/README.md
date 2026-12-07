# Índice de Architecture Decision Records

Fechas derivadas del historial Git: cambios de implementación de la arquitectura final del 2026-11-19 (`e5668ce` y commits asociados); cliente JavaFX integrado el 2026-11-18 (`f70ec09`); SAD de referencia actualizado el 2026-11-20 (`feac29b`); decisiones de la iteración 3 (ADR-013 a ADR-024) en los commits del 2026-12-06 que cada archivo cita en su campo Fecha. Cada ADR de la iteración 3 se registró en el commit que implementa la decisión o en el de documentación inmediatamente posterior (ADR-021 y ADR-022); el hash citado es el de la implementación. Las decisiones iniciales se contrastan con `docs/historico/Decisiones_Tecnicas_Banco_Preguntas_Saber_Pro.pdf`.

| ADR | Decisión | Estado | Fecha |
|---|---|---|---|
| [ADR-001](ADR-001-microservicios-eventos.md) | Microservicios y eventos | Aceptada | 2026-11-19 |
| [ADR-002](ADR-002-base-por-servicio-sqlite.md) | Base de datos propia por servicio con SQLite | Aceptada | 2026-11-19 |
| [ADR-003](ADR-003-token-firmado-compartido.md) | Token HMAC firmado y validación local | Aceptada | 2026-11-18 |
| [ADR-004](ADR-004-validacion-embebida.md) | Validación embebida en Banco | Aceptada | 2026-11-19 |
| [ADR-005](ADR-005-servicio-revision.md) | Revisión por pares ocupa el cuarto servicio | Aceptada | 2026-11-19 |
| [ADR-006](ADR-006-state-jerarquia.md) | State como jerarquía de clases | Aceptada | 2026-11-19 |
| [ADR-007](ADR-007-pipeline-filtros.md) | Pipeline de filtros | Aceptada | 2026-11-19 |
| [ADR-008](ADR-008-topologia-eventos-idempotencia.md) | Topología topic e idempotencia | Aceptada | 2026-11-19 |
| [ADR-009](ADR-009-cliente-escritorio-pendiente.md) | Cliente de escritorio: de banco local a consumidor de los servicios | Aceptada (parcial: Banco y Revisión) | 2026-12-06 |
| [ADR-010](ADR-010-autorizacion-transiciones-por-rol.md) | Autorización de cambios de estado por rol con Strategy | Aceptada | 2026-11-27 |
| [ADR-013](ADR-013-puertos-adaptadores-banco.md) | Puertos y adaptadores en los microservicios | Aceptada (implementada) | 2026-12-06 |
| [ADR-014](ADR-014-simulacro-service-strategy-builder.md) | Servicio de simulacros con Strategy y Builder | Aceptada | 2026-12-06 |
| [ADR-015](ADR-015-resolucion-y-calificacion-de-simulacros.md) | Resolución y calificación de simulacros: reloj desde la generación y calificación diferida | Aceptada | 2026-12-06 |
| [ADR-016](ADR-016-historial-estadisticas-y-reportes-de-simulacros.md) | Historial, estadísticas y reportes de simulacros: cálculo puro, reportes de solo lectura y roles | Aceptada | 2026-12-06 |
| [ADR-017](ADR-017-formato-de-evaluacion-de-revision.md) | Formato de evaluación en la revisión por pares: completo por construcción y dentro del dictamen | Aceptada | 2026-12-06 |
| [ADR-018](ADR-018-secretos-fuera-del-repositorio.md) | Secretos fuera del repositorio: sin valor por defecto, falla rápido y `.env` local | Aceptada | 2026-12-06 |
| [ADR-019](ADR-019-template-method-desglose-de-resultados.md) | Template Method para desglosar resultados por competencia, tema o dificultad | Aceptada | 2026-12-06 |
| [ADR-020](ADR-020-auditoria-de-accesos-y-actividad-por-usuario.md) | Auditoría de accesos (login correcto y fallido) y consulta de actividad por usuario | Aceptada | 2026-12-06 |
| [ADR-021](ADR-021-reenvio-de-eventos-no-publicados.md) | Reenvío de eventos que no se pudieron publicar: cola persistente con Decorator y scheduler | Aceptada | 2026-12-06 |
| [ADR-022](ADR-022-almacenamiento-para-varias-copias.md) | Almacenamiento para varias copias de un servicio: se mantiene SQLite y una sola copia por servicio | Aceptada | 2026-12-06 |
| [ADR-023](ADR-023-keycloak-proveedor-identidad.md) | Keycloak como proveedor de identidad (OIDC) detrás de un token interno | Aceptada | 2026-12-06 |
| [ADR-024](ADR-024-api-gateway.md) | API Gateway con Spring Cloud Gateway e intercambio de token | Aceptada | 2026-12-06 |

> **Numeración:** no existen ADR-011 ni ADR-012; no hay rastro de ellos en el repositorio ni en su historial, así que son números sin uso y no se reasignan para no romper referencias.

> El SAD de la iteración 2 (histórico, `entregables/historico/sprint-2/SAD_Banco_Preguntas_Iteracion2.pdf`), §8, agrupa D-001 a D-008, pero indica que no existían ADR individuales. Estos archivos formalizan las decisiones ya documentadas; no añaden alternativas nuevas. Ver también `docs/decisiones-iteracion-2.md`.

# ADR-010: Autorización de cambios de estado por rol con el patrón Strategy

- **Estado:** Propuesta
- **Fecha:** 2026-11-27

## Contexto

El endpoint `PATCH /preguntas/{id}/estado` solo comprobaba que el rol fuera `ADMINISTRADOR`, `AUTOR_PREGUNTAS` o `REVISOR`. Cualquiera de esos roles podía hacer cualquier transición legal según la máquina de estados; por ejemplo, un autor podía publicar una pregunta aprobada o un revisor podía enviarla a revisión. La tabla de permisos por cambio de estado quedó definida para la iteración 3, pero el equipo aún debe confirmarla.

## Decisión

Aplicar el patrón Strategy (GoF): una interfaz `TransitionPermissionStrategy` con una implementación por rol (`AuthorTransitionStrategy`, `ReviewerTransitionStrategy`, `AdministratorTransitionStrategy`) y un contexto `TransitionAuthorizer` que elige la estrategia según el texto del rol. Un rol sin estrategia registrada se deniega. La política se inyecta en `QuestionService` y se registra en `BancoConfig`.

La máquina de estados sigue siendo la única autoridad sobre la legalidad de una transición: un cambio imposible se rechaza con `409` para cualquier rol, y un cambio legal que el rol no tiene permitido se rechaza con `403` sin persistir ni publicar evento.

## Alternativas consideradas

- Condicionales por rol dentro de `QuestionService`: menos clases, pero concentra la política y complica agregar roles o probar la tabla completa.
- Permisos en el controlador: dejaría sin protección cualquier otra llamada al servicio.

## Consecuencias

Agregar un rol es agregar una estrategia y registrarla en `BancoConfig`. Los permisos quedan aislados y cubiertos por pruebas parametrizadas. El contrato HTTP no cambia salvo el nuevo `403` para un cambio legal no permitido al rol. La tabla de permisos queda en estado «Propuesta» hasta que el equipo la confirme; `RULES.md` documenta la versión vigente. Ver `banco-service/src/test/java/.../security/TransitionAuthorizerTest.java` y `banco-service/src/test/java/.../service/QuestionServiceTest.java`.

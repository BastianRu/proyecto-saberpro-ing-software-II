# ADR-013: Puertos y adaptadores en los microservicios

- **Estado:** Aceptada (implementada)
- **Fecha:** 2026-12-06 (historial Git: `1cf09ea`)
- **Escenarios de calidad que respalda:** QS15 y QS10 de `docs/escenarios-de-calidad.md`. (Este ADR citaba antes los escenarios M1 y M2 de un «MiniQAW v3», que no está en el repositorio.)

## Contexto

Los cuatro servicios separaban `domain`, `service`, `access`, `api`, `events` y `security`, pero las dependencias no estaban formalizadas como puertos: las interfaces de persistencia y mensajería vivían junto a sus implementaciones, y los DTO de eventos de entrada eran consumidos directamente por los casos de uso.

## Decisión

Se aplica arquitectura de puertos y adaptadores (hexagonal) a `auth-service`, `banco-service`, `revision-service` y `auditoria-service`, con la misma estructura:

- **Dominio:** modelo, jerarquía State y pipeline de filtros (en el Banco), sin dependencias de frameworks.
- **Aplicación:** casos de uso (`UserService`, `QuestionService`, `ReviewService`, `AuditService`), autorización y reglas de negocio.
  - **Puertos de entrada** (`application/port/in`): `IQuestionService`, `IUserService` y los DTO de eventos entrantes.
  - **Puertos de salida** (`application/port/out`): repositorios, publicador de eventos, cliente del Banco y hasher de contraseñas.
- **Adaptadores de entrada** (`adapter/in`): REST, filtros de token y listeners de RabbitMQ.
- **Adaptadores de salida** (`adapter/out`): persistencia SQLite, publicador RabbitMQ, cliente HTTP del Banco y Argon2.
- **Configuración** (`config`): ensamblaje de beans de Spring, único lugar que conoce clases concretas de ambos lados.

Regla de dependencia: los adaptadores dependen del dominio y de la aplicación, nunca al revés. El dominio y la aplicación no importan Spring, JDBC ni AMQP; se verificó con una búsqueda de imports sobre esos paquetes.

## Alternativas consideradas

- Mantener las capas clásicas con dependencias hacia abajo.
- Aplicar el enfoque solo a `banco-service` como piloto y dejar el resto para después.

Se eligió aplicarlo a los cuatro servicios para que la arquitectura sea uniforme y defendible en la Entrega 3; el costo fue un cambio mecánico de paquetes e imports, cubierto por las pruebas existentes.

## Consecuencias

Cambiar de base de datos o de broker implica escribir o reemplazar un adaptador sin tocar el dominio (M1, M2). Cuesta más interfaces y clases, y exige disciplina para que el dominio no importe clases de Spring ni de JDBC; hoy se verifica en revisión de pull request. Queda pendiente una prueba de arquitectura automática (por ejemplo ArchUnit) que falle si se rompe la regla de dependencia.

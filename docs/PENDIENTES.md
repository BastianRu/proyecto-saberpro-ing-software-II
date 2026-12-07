# Pendientes de arquitectura y operación

> Actualizado el 2026-12-06 tras verificar el código de los servicios, el gateway y el realm de Keycloak, y aceptar los ADR de la iteración 3. Las decisiones que ya están implementadas se retiraron de este listado; las dudas que requieren acuerdo del equipo o del profesor continúan marcadas.

## Resueltos en el código

- Existe `revision-service` (puerto 8083), con base propia, consumidor de `question.state-changed` y flujo de revisión por pares. Reemplaza el servicio de validación independiente sugerido inicialmente como cuarto servicio.
- La validación estructural está embebida como Pipeline de siete filtros en `banco-service`; no hay módulo de producción `validacion-service`.
- `auditoria-service` consume eventos de creación y cambio de estado; Revisión consume eventos de cambio de estado. Se configuran colas durables separadas.
- **Outbox de eventos del Banco (ADR-021):** `ReliableEventPublisher` envuelve al publicador RabbitMQ y guarda en `pending_events` los eventos que el broker no acepta; `OutboxRelayScheduler` los reenvía en orden cada 5 s. La ventana residual (caída entre guardar el cambio y guardar el evento) quedó documentada en ADR-021 y R1 del SAD; no se cerró con outbox transaccional por costo (ADR-021, alternativa descartada).
- **Secretos fuera del repositorio (ADR-018):** los cinco servicios exigen `AUTH_TOKEN_SECRET` sin valor por defecto; Compose se detiene sin `AUTH_TOKEN_SECRET` y `RABBITMQ_PASSWORD`. `scripts/verificar-secretos.sh` lo comprueba.
- **Auditoría de accesos (ADR-020):** `auth-service` publica `auth.login-succeeded`/`auth.login-failed`; `auditoria-service` los guarda en `access_records` y expone `GET /auditoria/usuarios/{login}` solo a administradores.
- **Formato de evaluación (ADR-017):** `EvaluationForm` completo por construcción, dentro de `POST /revisiones/{id}/dictamen`; escala 1 a 5 y criterios publicados en `GET /revisiones/formato`.
- **Autorización por cambio de estado (ADR-010):** Strategy por rol en `banco-service` (`TransitionAuthorizer` + tres estrategias), registrada en `BancoConfig`; tabla de permisos vigente en `RULES.md`.
- **Simulacros (ADR-014, ADR-015, ADR-016):** `simulacro-service` (8085) genera, resuelve, califica, lista historial, calcula estadísticas y reportes; Strategy + Builder + Template Method verificados con `HexagonalDependencyRuleTest` y `AccessControlTest`.
- **Cliente de escritorio (ADR-009, SCRUM-68):** el cliente usa Auth, Banco, Revisión, Auditoría y Simulacros por REST a través del gateway; tiene pantallas de simulacros, estadísticas y reportes (`SimulacroView`, `PerformanceView`, `ReportsView`).
- **Keycloak (ADR-023):** realm versionado en `keycloak/realm-saberpro.json` con los cinco roles, dos clientes OIDC y cinco usuarios de demostración; el login del cliente es OIDC y `auth-service` aprovisiona cada usuario registrado (perfil, contraseña y rol) antes de guardarlo en `auth.db`. Verificado contra los contenedores reales: registro → alta en Keycloak → login con JWT.
- **API Gateway (ADR-024):** `gateway-service` (8080) enruta a los cinco servicios, valida el JWT de Keycloak (RS256, emisor, vencimiento) y lo canjea por el token interno; el cliente ya no conoce los puertos de los servicios. Verificado contra los contenedores reales, incluida la matriz de roles (201 para autor, 403 para estudiante, 401 sin token, 401 con el JWT presentado directo al servicio).

## Pendientes del equipo

1. **Llamadas HTTP del cliente en el hilo de JavaFX:** las llamadas REST del cliente son síncronas con timeout de 5 s y congelan la ventana mientras esperan. Pasarlas a tareas en segundo plano (`src/.../ui/Async.java` ya existe como base).
2. **Clases locales sin uso en el cliente:** retirar `SQLiteUserRepository`, `DatabaseConnection`, `Argon2PasswordHasher` y `UserService` de `src/` (heredados de la iteración 1, ya no se usan en el flujo principal).
3. **Mensajes fallidos:** Revisión y Auditoría reintentan hasta 3 veces y luego descartan sin DLQ (`revision-service/src/main/resources/application.properties`, `auditoria-service/src/main/resources/application.properties`). Definir retención, alerta y recuperación.
4. **Persistencia del broker:** Compose sí define volumen `rabbitmq-data` para RabbitMQ; falta verificar retención ante reinicio/pérdida del contenedor con una prueba real.
5. **Consistencia del flujo de revisión:** si Banco acepta el cambio y falla la persistencia posterior en `revision.db`, ambos servicios pueden quedar en estados distintos. Definir recuperación/reconciliación.
6. **SQLite y escalabilidad:** el equipo decidió mantener SQLite y una sola copia por servicio (ADR-022); el camino a PostgreSQL (54–80 h, piloto en Auditoría) queda documentado en `docs/analisis-almacenamiento.md`. Falta confirmar con el profesor que el límite es aceptable (escenario QS14 no cumplido por decisión).
7. **Gestión del secreto:** el secreto ya no tiene valor por defecto ni está en el repositorio (ADR-018); se entrega por entorno. Falta definir custodia y rotación en cualquier demostración no local.
8. **Esquema temporal del token:** el formato de vencimiento ISO-8601 compartido debe seguir siendo interoperable. Acordar el tratamiento de zonas horarias antes de distribuir servicios en entornos heterogéneos.
9. **CI y cobertura:** no se encontró `.github/workflows/` ni configuración de cobertura JaCoCo. Definir automatización y umbral si el curso lo exige.
10. **Prueba de punta a punta:** no hay prueba automatizada del flujo con los servicios, Keycloak y RabbitMQ; la colección de Postman aún no incluye `simulacro-service` ni el login OIDC por el gateway. Ver DT4, DT7 y DT8 del SAD.
11. **Identidad en producción:** el gateway y Keycloak no tienen réplicas ni TLS, y deshabilitar un usuario no corta su sesión hasta que vencen el JWT (5 min) y el token interno (10 min). Una baja o un cambio de contraseña hechos solo en la consola de Keycloak dejan `auth.db` desactualizado; definir sincronización inversa o eventos. Ver R8–R10 del SAD.
12. **Endpoint heredado de login:** `POST /login` de `auth-service` todavía emite el token interno con la contraseña de `auth.db`, y los puertos 8081–8085 siguen publicados. Retirar el endpoint y cerrar los puertos antes de mostrar el sistema fuera del entorno local. Ver DT9 del SAD.
13. **Documentación de usuario y prototipos:** confirmar material de usuario y prototipos, que no pueden inferirse del código.
14. **Valores provisionales por confirmar:** duración del simulacro (60 min, `SIMULACRO_TIME_LIMIT_MINUTES`), mínimo de respondidas por competencia (5, `SIMULACRO_MIN_ANSWERED`), escala 1 a 5 del formato de evaluación (ADR-017), y que «coordinadores» se cubren con docente y administrador (ADR-016).

## Pendientes del profesor

- Confirmar cuáles son los «patrones vistos» requeridos para el criterio académico.
- Validar si la arquitectura con SQLite y una sola copia por servicio cumple las expectativas del enunciado sobre escalabilidad y motor de base de datos (ADR-022, QS14).
- Confirmar que la integración de Keycloak y del API Gateway (ADR-023, ADR-024) satisface el requisito de «patrones disponibles a través de Keycloak» y de API Gateway sin migrar los cinco servicios a validar el JWT directamente.
- Validar el alcance de HU05 (asignación automática de revisores) y las estimaciones de esfuerzo propuestas en el MiniQAW.
- Validar los valores provisionales (duración del simulacro, mínimo de respondidas, escala de evaluación).

## Pendientes de Jira

- Adjuntar Product Backlog, Sprint Backlog, Task Board y Burndown Chart; son evidencias del gestor de tareas, no artefactos inferibles desde el repositorio.
- Adjuntar revisión/aprobación de Pull Request, aceptación del Product Owner y captura del entorno de demostración.
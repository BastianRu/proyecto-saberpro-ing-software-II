# simulacro-service

Microservicio de **Simulacros** (puerto `8085`, base de datos propia `simulacro.db`). Implementa HU06.1 (generar un simulacro) y HU06.2 (resolverlo con tiempo máximo y calificación automática).

## Cómo funciona

1. Un `ESTUDIANTE` pide un simulacro: cantidad de preguntas y, opcionalmente, competencia, tema y dificultad.
2. El servicio valida la solicitud y pide al Banco (`GET /preguntas?state=PUBLICADA&...`, con el token del estudiante) las preguntas publicadas.
3. `SimulacroBuilder` aplica los criterios de selección (Strategy), sortea la cantidad pedida sin repetir y entrega un `Simulacro` completo y válido.
4. Se guarda el simulacro con una **copia** de cada pregunta (incluida su opción correcta, para calificar después) y se responde al estudiante **sin** la opción correcta ni la justificación.
5. El estudiante responde pregunta por pregunta y envía. El tiempo corre desde que se genera. Al enviar, o al agotarse el tiempo, se califica: lo no respondido cuenta como incorrecto. Ya calificado, se muestra el puntaje, cuáles acertó y la opción correcta de cada una; no se puede modificar.

## Arquitectura (puertos y adaptadores)

```text
com.unicauca.lisw2t2g08.simulacro
├── domain/        Simulacro (agregado con estado), ExamQuestion, Score, SimulacroFilter, SimulacroBuilder (Builder),
│                  SelectionCriterion + Competence/Topic/DifficultyCriterion (Strategy)
├── application/   SimulacroService; port/in: ISimulacroService; port/out: IQuestionBankClient, ISimulacroRepository
├── adapter/in/    rest (SimulacroController, ApiExceptionHandler), security (BearerAuthFilter, TokenVerifier)
├── adapter/out/   client (RestQuestionBankClient), persistence (SQLiteSimulacroRepository)
└── config/        SimulacroConfig (raíz de composición)
```

`HexagonalDependencyRuleTest` falla si el dominio o la aplicación importan Spring, JDBC, Jackson, HTTP o un adaptador.

## Reglas

- Solo el rol `ESTUDIANTE` genera simulacros.
- Solo se usan preguntas `PUBLICADA`; se eligen al azar y no se repiten.
- Los filtros son opcionales y combinables (todos deben cumplirse).
- Si hay menos preguntas elegibles que las pedidas, no se genera: responde `422` con cuántas se pidieron y cuántas hay.
- El tiempo máximo es provisional (`SIMULACRO_TIME_LIMIT_MINUTES`, 60 por defecto) hasta que el equipo confirme la duración.
- Si el tiempo se agota sin enviar, se califica con lo respondido, con la hora del vencimiento. No hay proceso en segundo plano: ocurre al primer acceso posterior (ver ADR-015).
- Solo el estudiante dueño del simulacro lo consulta, responde y envía.

## Endpoints (con `Authorization: Bearer <token>`)

| Método | Ruta | Respuestas |
|---|---|---|
| `POST` | `/simulacros` — `{"competence":"...","topic":"...","difficulty":"BAJA\|MEDIA\|ALTA","quantity":10}` (solo `quantity` es obligatorio) | `201`, `400`, `401`, `403`, `422` (`requested`, `available`), `503` (Banco sin respuesta) |
| `GET` | `/simulacros/{id}` — estado, tiempo restante y, si está calificado, puntaje y resultado por pregunta | `200`, `403`, `404` |
| `PUT` | `/simulacros/{id}/respuestas/{preguntaId}` — `{"option": 2}` (índice desde 0; reemplaza la respuesta anterior) | `200`, `400`, `403`, `404`, `409` |
| `POST` | `/simulacros/{id}/enviar` — califica | `200`, `403`, `404`, `409` |

## Ejecución

```bash
cd simulacro-service
mvn test
mvn spring-boot:run         # http://localhost:8085 (el Banco debe estar en 8082)
```

Variables: `SIMULACRO_DB_URL`, `SIMULACRO_BANCO_URL`, `SIMULACRO_TIME_LIMIT_MINUTES`, `AUTH_TOKEN_SECRET`. En Compose: `docker compose up -d --build` desde la raíz.

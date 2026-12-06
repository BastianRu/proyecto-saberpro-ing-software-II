# simulacro-service

Microservicio de **Simulacros** (puerto `8085`, base de datos propia `simulacro.db`). Implementa HU06.1 (generar un simulacro), HU06.2 (resolverlo con tiempo máximo y calificación automática), HU06.3 (historial), HU07.1 y HU07.2 (estadísticas y fortalezas y debilidades del estudiante) y HU07.3 (reportes para docentes y administradores).

## Cómo funciona

1. Un `ESTUDIANTE` pide un simulacro: cantidad de preguntas y, opcionalmente, competencia, tema y dificultad.
2. El servicio valida la solicitud y pide al Banco (`GET /preguntas?state=PUBLICADA&...`, con el token del estudiante) las preguntas publicadas.
3. `SimulacroBuilder` aplica los criterios de selección (Strategy), sortea la cantidad pedida sin repetir y entrega un `Simulacro` completo y válido.
4. Se guarda el simulacro con una **copia** de cada pregunta (incluida su opción correcta, para calificar después) y se responde al estudiante **sin** la opción correcta ni la justificación.
5. El estudiante responde pregunta por pregunta y envía. El tiempo corre desde que se genera. Al enviar, o al agotarse el tiempo, se califica: lo no respondido cuenta como incorrecto. Ya calificado, se muestra el puntaje, cuáles acertó y la opción correcta de cada una; no se puede modificar.
6. El estudiante consulta su historial y sus estadísticas (promedio, evolución, aciertos por competencia). Docentes y administradores consultan reportes por estudiante y por competencia. Todo se calcula en el dominio (`Performance`) sobre los simulacros calificados.

## Arquitectura (puertos y adaptadores)

```text
com.unicauca.lisw2t2g08.simulacro
├── domain/        Simulacro (agregado con estado), ExamQuestion, Score, SimulacroFilter, SimulacroBuilder (Builder),
│                  SelectionCriterion + Competence/Topic/DifficultyCriterion (Strategy),
│                  Performance, ProgressPoint (cálculo de desempeño),
│                  ResultBreakdown + Competence/Topic/DifficultyBreakdown (Template Method)
├── application/   SimulacroService, PerformanceService; port/in: ISimulacroService, IPerformanceService; port/out: IQuestionBankClient, ISimulacroRepository
├── adapter/in/    rest (SimulacroController, PerformanceController, ApiExceptionHandler), security (BearerAuthFilter, TokenVerifier)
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
- Solo cuentan los simulacros calificados. El promedio es el de los porcentajes de cada simulacro; la evolución va en orden cronológico.
- Por competencia, el porcentaje es acertadas sobre presentadas (lo no respondido cuenta como incorrecto). Una competencia se evalúa solo con un mínimo de preguntas respondidas (`SIMULACRO_MIN_ANSWERED`, 5 por defecto, provisional). La mejor y la peor se destacan solo si hay al menos dos evaluadas con porcentajes distintos.
- Estadísticas propias: solo `ESTUDIANTE`. Reportes: solo `DOCENTE` y `ADMINISTRADOR` (el «coordinador» del enunciado se cubre con ellos, por confirmar). Autores y revisores no ven resultados de estudiantes.
- Historial, estadísticas y reportes no escriben: un simulacro vencido sin enviar cuenta como calificado en memoria (ver ADR-016).

## Endpoints (con `Authorization: Bearer <token>`)

| Método | Ruta | Respuestas |
|---|---|---|
| `POST` | `/simulacros` — `{"competence":"...","topic":"...","difficulty":"BAJA\|MEDIA\|ALTA","quantity":10}` (solo `quantity` es obligatorio) | `201`, `400`, `401`, `403`, `422` (`requested`, `available`), `503` (Banco sin respuesta) |
| `GET` | `/simulacros/{id}` — estado, tiempo restante y, si está calificado, puntaje y resultado por pregunta | `200`, `403`, `404` |
| `PUT` | `/simulacros/{id}/respuestas/{preguntaId}` — `{"option": 2}` (índice desde 0; reemplaza la respuesta anterior) | `200`, `400`, `403`, `404`, `409` |
| `POST` | `/simulacros/{id}/enviar` — califica | `200`, `403`, `404`, `409` |
| `GET` | `/simulacros` — historial propio, del más reciente al más antiguo (fecha, filtros, puntaje); el detalle es `GET /simulacros/{id}` | `200`, `403` |
| `GET` | `/estadisticas/mias` — cantidad, promedio y evolución del puntaje | `200`, `403` |
| `GET` | `/estadisticas/mias/competencias` — aciertos por competencia, mejor y peor | `200`, `403` |
| `GET` | `/estadisticas/mias/desglose?por=competencia\|tema\|dificultad` — mismo cálculo por otra dimensión (Template Method) | `200`, `400`, `403` |
| `GET` | `/reportes/estudiantes` — resumen de cada estudiante (docente, administrador) | `200`, `403` |
| `GET` | `/reportes/estudiantes/{login}` — progreso y competencias de un estudiante | `200`, `403` |
| `GET` | `/reportes/competencias` — competencias de todos los estudiantes juntos | `200`, `403` |

Sin token válido, todas responden `401`.

## Ejecución

```bash
cd simulacro-service
mvn test
mvn spring-boot:run         # http://localhost:8085 (el Banco debe estar en 8082)
```

Variables: `SIMULACRO_DB_URL`, `SIMULACRO_BANCO_URL`, `SIMULACRO_TIME_LIMIT_MINUTES`, `SIMULACRO_MIN_ANSWERED`, `AUTH_TOKEN_SECRET`. En Compose: `docker compose up -d --build` desde la raíz.

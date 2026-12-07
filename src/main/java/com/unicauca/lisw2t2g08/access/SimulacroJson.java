package com.unicauca.lisw2t2g08.access;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroStatus;
import com.unicauca.lisw2t2g08.domain.SimulacroSummary;

/**
 * Traduce el JSON de simulacro-service a los modelos del cliente. Lo comparten los dos adaptadores
 * ({@code RestSimulacroClient} y {@code RestPerformanceClient}); los campos que el servicio omite
 * cuando no aplican (porcentaje sin evaluar, puntaje sin calificar) llegan como {@code null}.
 */
final class SimulacroJson {

    private SimulacroJson() {
    }

    // ---- simulacros

    static Simulacro simulacro(JsonNode n) {
        List<Simulacro.Question> questions = new ArrayList<>();
        n.path("questions").forEach(q -> {
            List<String> options = new ArrayList<>();
            q.path("options").forEach(o -> options.add(o.asText()));
            questions.add(new Simulacro.Question(q.path("id").asText(), text(q, "name"), text(q, "context"),
                    text(q, "statement"), options, text(q, "competence"), text(q, "topic"), text(q, "difficulty"),
                    integer(q, "selectedOption"), q.hasNonNull("correct") ? q.get("correct").asBoolean() : null,
                    integer(q, "correctOption")));
        });
        return new Simulacro(n.path("id").asText(), text(n, "student"),
                SimulacroStatus.valueOf(n.path("status").asText()), instant(n, "createdAt"), instant(n, "deadline"),
                n.path("timeLimitSeconds").asLong(), n.path("remainingSeconds").asLong(), n.path("quantity").asInt(),
                filter(n.path("filter")), questions, score(n.path("score")), instant(n, "submittedAt"));
    }

    static SimulacroSummary summary(JsonNode n) {
        return new SimulacroSummary(n.path("id").asText(), SimulacroStatus.valueOf(n.path("status").asText()),
                instant(n, "createdAt"), filter(n.path("filter")), n.path("quantity").asInt(), score(n.path("score")),
                instant(n, "submittedAt"));
    }

    private static Simulacro.Filter filter(JsonNode n) {
        return new Simulacro.Filter(text(n, "competence"), text(n, "topic"), text(n, "difficulty"));
    }

    private static Simulacro.Score score(JsonNode n) {
        return n.isMissingNode() || n.isNull() ? null
                : new Simulacro.Score(n.path("correct").asInt(), n.path("total").asInt(), n.path("percentage").asDouble());
    }

    // ---- seguimiento

    static Performance.Group group(JsonNode n) {
        return n.isMissingNode() || n.isNull() ? null
                : new Performance.Group(n.path("name").asText(n.path("competence").asText()), n.path("total").asInt(),
                        n.path("answered").asInt(), n.path("correct").asInt(), n.path("evaluated").asBoolean(),
                        decimal(n, "percentage"));
    }

    /** Sirve para {@code CompetencesView} y {@code BreakdownView}: ambas traen la lista de grupos y el mejor y el peor. */
    static Performance.Grouped grouped(JsonNode n, String dimension) {
        JsonNode list = n.has("groups") ? n.get("groups") : n.path("competences");
        List<Performance.Group> groups = new ArrayList<>();
        list.forEach(g -> groups.add(group(g)));
        return new Performance.Grouped(n.hasNonNull("dimension") ? n.get("dimension").asText() : dimension,
                n.path("minAnswered").asInt(), groups, group(n.path("strongest")), group(n.path("weakest")));
    }

    static Performance.Progress progress(JsonNode n) {
        List<Performance.ProgressPoint> points = new ArrayList<>();
        n.path("evolution").forEach(p -> points.add(new Performance.ProgressPoint(p.path("simulacroId").asText(),
                instant(p, "submittedAt"), p.path("percentage").asDouble())));
        return new Performance.Progress(n.path("simulacros").asInt(), decimal(n, "averagePercentage"), points);
    }

    // ---- campos opcionales

    private static String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }

    private static Integer integer(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asInt() : null;
    }

    private static Double decimal(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asDouble() : null;
    }

    private static Instant instant(JsonNode n, String field) {
        return n.hasNonNull(field) ? Instant.parse(n.get(field).asText()) : null;
    }
}

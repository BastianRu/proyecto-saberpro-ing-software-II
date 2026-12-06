package com.unicauca.lisw2t2g08.access;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Question;
import com.unicauca.lisw2t2g08.domain.QuestionCriteria;
import com.unicauca.lisw2t2g08.domain.QuestionDistractors;
import com.unicauca.lisw2t2g08.domain.QuestionDraft;
import com.unicauca.lisw2t2g08.domain.QuestionState;
import com.unicauca.lisw2t2g08.domain.QuestionStateChange;
import com.unicauca.lisw2t2g08.domain.QuestionStatistics;
import com.unicauca.lisw2t2g08.infra.Subject;
import com.unicauca.lisw2t2g08.service.IQuestionService;

/**
 * Implementacion de {@link IQuestionService} que consume banco-service (preguntas) y
 * auditoria-service (historial de cambios de estado) por REST.
 *
 * <p>Reemplaza al servicio local de la iteracion 1. Las reglas ya no se aplican aqui: la
 * validacion estructural, la maquina de estados y los permisos por rol viven en el Banco, y este
 * adaptador solo traduce entre los objetos del cliente y el JSON del servicio. Sigue siendo el
 * {@link Subject} del patron Observer: despues de cada cambio consulta las estadisticas y avisa a
 * las vistas suscritas.
 *
 * <p>El usuario que cambia un estado lo toma el Banco del token, no de un parametro: por eso el
 * argumento {@code username} de {@link #changeState(String, QuestionState, String)} se ignora.
 */
public class RestQuestionService extends Subject implements IQuestionService {

    private final RestJsonClient banco;
    private final RestJsonClient auditoria;

    /**
     * @param bancoUrl     direccion de banco-service.
     * @param auditoriaUrl direccion de auditoria-service.
     * @param session      sesion activa, de la que se toma el token de cada peticion.
     */
    public RestQuestionService(String bancoUrl, String auditoriaUrl, CurrentSession session) {
        this.banco = new RestJsonClient(bancoUrl, "el servicio de preguntas", session);
        this.auditoria = new RestJsonClient(auditoriaUrl, "el servicio de auditoria", session);
    }

    @Override
    public List<Question> listQuestions() {
        return searchQuestions(null);
    }

    @Override
    public Optional<Question> findById(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        RestJsonClient.Response response = banco.get("/preguntas/" + encode(id));
        if (response.is(404)) {
            return Optional.empty();
        }
        requireStatus(response, 200);
        return Optional.of(toQuestion(response.body()));
    }

    @Override
    public Question createQuestion(QuestionDraft draft) {
        if (draft == null) {
            throw new IllegalArgumentException("El borrador de la pregunta es obligatorio");
        }
        RestJsonClient.Response response = banco.post("/preguntas", toJson(draft));
        requireStatus(response, 201);
        notifyAllObservers(getStatistics());
        return toQuestion(response.body());
    }

    @Override
    public Question updateQuestion(String id, QuestionDraft draft) {
        if (draft == null) {
            throw new IllegalArgumentException("El borrador de la pregunta es obligatorio");
        }
        RestJsonClient.Response response = banco.put("/preguntas/" + encode(id), toJson(draft));
        if (response.is(404)) {
            throw new IllegalStateException("La pregunta no existe en el banco");
        }
        requireStatus(response, 200);
        notifyAllObservers(getStatistics());
        return toQuestion(response.body());
    }

    @Override
    public List<Question> searchQuestions(QuestionCriteria criteria) {
        RestJsonClient.Response response = banco.get("/preguntas" + queryOf(criteria));
        requireStatus(response, 200);
        List<Question> questions = new ArrayList<>();
        response.body().forEach(node -> questions.add(toQuestion(node)));
        return questions;
    }

    @Override
    public boolean changeState(String id, QuestionState newState, String username) {
        ObjectNode body = banco.newObject();
        body.put("state", newState.name());
        RestJsonClient.Response response = banco.patch("/preguntas/" + encode(id) + "/estado", body);
        if (response.is(404)) {
            return false; // mismo contrato que el servicio local: pregunta inexistente = no se actualizo
        }
        requireStatus(response, 200);
        notifyAllObservers(getStatistics());
        return true;
    }

    @Override
    public List<QuestionStateChange> stateHistory(String id) {
        if (id == null || id.isBlank()) {
            return List.of();
        }
        RestJsonClient.Response response = auditoria.get("/auditoria/preguntas/" + encode(id));
        requireStatus(response, 200, auditoria);
        List<QuestionStateChange> history = new ArrayList<>();
        for (JsonNode entry : response.body()) {
            history.add(toStateChange(id, entry));
        }
        return history;
    }

    @Override
    public QuestionStatistics getStatistics() {
        RestJsonClient.Response response = banco.get("/preguntas/estadisticas");
        requireStatus(response, 200);
        Map<QuestionState, Integer> counts = new EnumMap<>(QuestionState.class);
        JsonNode byState = response.body().path("byState");
        for (QuestionState state : QuestionState.values()) {
            counts.put(state, byState.path(state.name()).path("count").asInt(0));
        }
        return new QuestionStatistics(counts);
    }

    // ---- traduccion entre el dominio del cliente y el JSON de los servicios

    private void requireStatus(RestJsonClient.Response response, int expected) {
        requireStatus(response, expected, banco);
    }

    private static void requireStatus(RestJsonClient.Response response, int expected, RestJsonClient origin) {
        if (!response.is(expected)) {
            throw origin.errorFor(response);
        }
    }

    private ObjectNode toJson(QuestionDraft draft) {
        ObjectNode body = banco.newObject();
        body.put("name", draft.getName());
        body.put("context", draft.getContext());
        body.put("directQuestion", draft.getDirectQuestion());
        ArrayNode options = body.putArray("options");
        draft.getOptions().forEach(options::add);
        body.put("correctIndex", draft.getCorrectIndex());
        body.put("justification", draft.getJustification());
        body.put("bibliography", draft.getBibliography());
        body.put("competence", draft.getCompetence());
        body.put("topic", draft.getTopic());
        body.put("subtopic", draft.getSubtopic());
        if (draft.getDifficulty() != null) {
            body.put("difficulty", draft.getDifficulty().name());
        }
        return body;
    }

    private static Question toQuestion(JsonNode node) {
        List<String> options = new ArrayList<>();
        node.path("options").forEach(o -> options.add(o.asText()));
        DifficultyLevel difficulty = node.hasNonNull("difficulty")
                ? DifficultyLevel.valueOf(node.get("difficulty").asText()) : null;
        return new Question(node.path("id").asText(), node.path("name").asText(), node.path("context").asText(),
                node.path("directQuestion").asText(),
                new QuestionDistractors(options, node.path("correctIndex").asInt(-1)),
                node.path("justification").asText(), node.path("bibliography").asText(),
                node.path("competence").asText(), node.path("topic").asText(), node.path("subtopic").asText(),
                difficulty, QuestionState.valueOf(node.path("state").asText()));
    }

    /**
     * Una entrada de auditoria es un cambio de estado si trae el estado nuevo. La de creacion no lo
     * trae: se presenta como alta (sin estado de origen) en Borrador, que es como nace toda pregunta.
     */
    private static QuestionStateChange toStateChange(String questionId, JsonNode entry) {
        QuestionState from = entry.hasNonNull("previousState")
                ? QuestionState.valueOf(entry.get("previousState").asText()) : null;
        QuestionState to = entry.hasNonNull("newState")
                ? QuestionState.valueOf(entry.get("newState").asText()) : QuestionState.BORRADOR;
        LocalDateTime at = entry.hasNonNull("occurredAt")
                ? LocalDateTime.ofInstant(Instant.parse(entry.get("occurredAt").asText()), ZoneId.systemDefault())
                : null;
        return new QuestionStateChange(questionId, from, to, entry.path("username").asText(null), at);
    }

    /** Filtros de la consulta como parametros de URL; solo se envian los informados. */
    private static String queryOf(QuestionCriteria criteria) {
        if (criteria == null) {
            return "";
        }
        List<String> parts = new ArrayList<>();
        add(parts, "text", criteria.getText());
        add(parts, "competence", criteria.getCompetence());
        add(parts, "topic", criteria.getTopic());
        add(parts, "subtopic", criteria.getSubtopic());
        if (criteria.getState() != null) {
            add(parts, "state", criteria.getState().name());
        }
        if (criteria.getDifficulty() != null) {
            add(parts, "difficulty", criteria.getDifficulty().name());
        }
        return parts.isEmpty() ? "" : "?" + String.join("&", parts);
    }

    private static void add(List<String> parts, String name, String value) {
        if (value != null && !value.isBlank()) {
            parts.add(name + "=" + encode(value.trim()));
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

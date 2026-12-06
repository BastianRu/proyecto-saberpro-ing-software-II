package com.unicauca.lisw2t2g08.simulacro.adapter.out.client;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.IQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/**
 * Adaptador de salida: implementa IQuestionBankClient sobre HTTP (java.net.http) y JSON (Jackson).
 * Llama a {@code GET /preguntas?state=PUBLICADA&...} del Banco y traduce la respuesta a objetos de
 * dominio, de modo que el núcleo no conoce el formato del Banco.
 */
public class RestQuestionBankClient implements IQuestionBankClient {

    private static final Logger LOG = LoggerFactory.getLogger(RestQuestionBankClient.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String PUBLISHED = "PUBLICADA";

    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    public RestQuestionBankClient(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public List<ExamQuestion> findPublished(SimulacroFilter filter, String bearerToken) {
        HttpResponse<String> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/preguntas?" + query(filter)))
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + bearerToken)
                    .GET()
                    .build();
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new QuestionBankUnavailableException("Se interrumpió la conexión con el Banco", e);
        } catch (IOException e) {
            throw new QuestionBankUnavailableException("No se pudo contactar el Banco en " + baseUrl, e);
        }
        if (response.statusCode() != 200) {
            throw new QuestionBankUnavailableException(
                    "Respuesta inesperada del Banco (HTTP " + response.statusCode() + ")", null);
        }
        return parse(response.body());
    }

    // Construye el query string; URLEncoder deja seguros los espacios y tildes de competencias y temas
    private static String query(SimulacroFilter filter) {
        StringBuilder query = new StringBuilder("state=").append(PUBLISHED);
        append(query, "competence", filter.competence());
        append(query, "topic", filter.topic());
        append(query, "difficulty", filter.difficulty() == null ? null : filter.difficulty().name());
        return query.toString();
    }

    private static void append(StringBuilder query, String name, String value) {
        if (value != null) {
            query.append('&').append(name).append('=').append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        }
    }

    private List<ExamQuestion> parse(String body) {
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (IOException e) {
            throw new QuestionBankUnavailableException("El Banco devolvió una respuesta que no es JSON", e);
        }
        if (root == null || !root.isArray()) {
            throw new QuestionBankUnavailableException("El Banco devolvió una respuesta con formato inesperado", null);
        }
        List<ExamQuestion> questions = new ArrayList<>();
        for (JsonNode node : root) {
            // El Banco ya filtra por estado, pero un simulacro nunca debe incluir una no publicada
            if (!PUBLISHED.equals(node.path("state").asText())) {
                continue;
            }
            try {
                questions.add(toQuestion(node));
            } catch (IllegalArgumentException e) {
                // Una pregunta mal formada no debe impedir generar el simulacro con las demás
                LOG.warn("Se omite la pregunta {} del Banco: {}", node.path("id").asText("?"), e.getMessage());
            }
        }
        return questions;
    }

    private static ExamQuestion toQuestion(JsonNode node) {
        List<String> options = new ArrayList<>();
        node.path("options").forEach(option -> options.add(option.asText()));
        return new ExamQuestion(node.path("id").asText(null), node.path("name").asText(null),
                node.path("context").asText(null), node.path("directQuestion").asText(null), options,
                node.path("correctIndex").asInt(-1), node.path("competence").asText(null),
                node.path("topic").asText(null), difficulty(node.path("difficulty").asText(null)));
    }

    private static DifficultyLevel difficulty(String text) {
        if (text == null) {
            return null;
        }
        try {
            return DifficultyLevel.valueOf(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

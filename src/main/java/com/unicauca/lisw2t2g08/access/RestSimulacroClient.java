package com.unicauca.lisw2t2g08.access;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroSummary;
import com.unicauca.lisw2t2g08.service.ISimulacroService;

/**
 * Implementacion de {@link ISimulacroService} que consume simulacro-service por REST. Es el unico lugar
 * del cliente que conoce las rutas y el JSON de los simulacros.
 */
public class RestSimulacroClient implements ISimulacroService {

    private final RestJsonClient simulacros;

    /**
     * @param baseUrl direccion de simulacro-service.
     * @param session sesion activa, de la que se toma el token de cada peticion.
     */
    public RestSimulacroClient(String baseUrl, CurrentSession session) {
        this.simulacros = new RestJsonClient(baseUrl, "el servicio de simulacros", session);
    }

    @Override
    public Simulacro generate(String competence, String topic, DifficultyLevel difficulty, int quantity) {
        ObjectNode body = simulacros.newObject();
        putIfPresent(body, "competence", competence);
        putIfPresent(body, "topic", topic);
        if (difficulty != null) {
            body.put("difficulty", difficulty.name());
        }
        body.put("quantity", quantity);
        RestJsonClient.Response response = simulacros.post("/simulacros", body);
        if (!response.is(201)) {
            throw simulacros.errorFor(response);
        }
        return SimulacroJson.simulacro(response.body());
    }

    @Override
    public List<SimulacroSummary> history() {
        List<SimulacroSummary> items = new ArrayList<>();
        ok(simulacros.get("/simulacros")).body().forEach(node -> items.add(SimulacroJson.summary(node)));
        return items;
    }

    @Override
    public Simulacro get(String simulacroId) {
        return SimulacroJson.simulacro(ok(simulacros.get("/simulacros/" + encode(simulacroId))).body());
    }

    @Override
    public Simulacro answer(String simulacroId, String questionId, int optionIndex) {
        ObjectNode body = simulacros.newObject();
        body.put("option", optionIndex);
        return SimulacroJson.simulacro(ok(simulacros.put(
                "/simulacros/" + encode(simulacroId) + "/respuestas/" + encode(questionId), body)).body());
    }

    @Override
    public Simulacro submit(String simulacroId) {
        return SimulacroJson.simulacro(ok(simulacros.post("/simulacros/" + encode(simulacroId) + "/enviar", null)).body());
    }

    private RestJsonClient.Response ok(RestJsonClient.Response response) {
        if (!response.is(200)) {
            throw simulacros.errorFor(response);
        }
        return response;
    }

    // Un filtro vacio se omite: el servicio lo trataria como un valor que ninguna pregunta tiene
    private static void putIfPresent(ObjectNode body, String field, String value) {
        if (value != null && !value.isBlank()) {
            body.put(field, value.trim());
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}

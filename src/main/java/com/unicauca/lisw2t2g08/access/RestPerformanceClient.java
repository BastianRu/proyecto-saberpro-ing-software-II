package com.unicauca.lisw2t2g08.access;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.unicauca.lisw2t2g08.domain.BreakdownDimension;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.service.IPerformanceService;

/**
 * Implementacion de {@link IPerformanceService} que consume las rutas de estadisticas y reportes de
 * simulacro-service. El servicio decide quien ve que: un rol que no corresponde recibe 403, que aqui
 * llega como {@link IllegalStateException} con el mensaje del servicio.
 */
public class RestPerformanceClient implements IPerformanceService {

    private final RestJsonClient simulacros;

    /**
     * @param baseUrl direccion de simulacro-service.
     * @param session sesion activa, de la que se toma el token de cada peticion.
     */
    public RestPerformanceClient(String baseUrl, CurrentSession session) {
        this.simulacros = new RestJsonClient(baseUrl, "el servicio de simulacros", session);
    }

    @Override
    public Performance.Progress myProgress() {
        return SimulacroJson.progress(ok(simulacros.get("/estadisticas/mias")));
    }

    @Override
    public Performance.Grouped myCompetences() {
        return SimulacroJson.grouped(ok(simulacros.get("/estadisticas/mias/competencias")),
                BreakdownDimension.COMPETENCIA.getCode());
    }

    @Override
    public Performance.Grouped myBreakdown(BreakdownDimension dimension) {
        return SimulacroJson.grouped(ok(simulacros.get("/estadisticas/mias/desglose?por=" + dimension.getCode())),
                dimension.getCode());
    }

    @Override
    public List<Performance.StudentSummary> studentsReport() {
        List<Performance.StudentSummary> students = new ArrayList<>();
        ok(simulacros.get("/reportes/estudiantes")).forEach(n -> students.add(new Performance.StudentSummary(
                n.path("student").asText(), n.path("simulacros").asInt(),
                n.hasNonNull("averagePercentage") ? n.get("averagePercentage").asDouble() : null,
                SimulacroJson.group(n.path("strongest")), SimulacroJson.group(n.path("weakest")))));
        return students;
    }

    @Override
    public Performance.StudentReport studentReport(String login) {
        JsonNode n = ok(simulacros.get("/reportes/estudiantes/"
                + URLEncoder.encode(login, StandardCharsets.UTF_8).replace("+", "%20")));
        return new Performance.StudentReport(n.path("student").asText(login),
                SimulacroJson.progress(n.path("progress")),
                SimulacroJson.grouped(n.path("competences"), BreakdownDimension.COMPETENCIA.getCode()));
    }

    @Override
    public Performance.CompetencesReport competencesReport() {
        JsonNode n = ok(simulacros.get("/reportes/competencias"));
        return new Performance.CompetencesReport(n.path("simulacros").asInt(),
                n.hasNonNull("averagePercentage") ? n.get("averagePercentage").asDouble() : null,
                SimulacroJson.grouped(n.path("competences"), BreakdownDimension.COMPETENCIA.getCode()));
    }

    // Devuelve el cuerpo de una respuesta 200; cualquier otro codigo se traduce a la excepcion que corresponde
    private JsonNode ok(RestJsonClient.Response response) {
        if (!response.is(200)) {
            throw simulacros.errorFor(response);
        }
        return response.body();
    }
}

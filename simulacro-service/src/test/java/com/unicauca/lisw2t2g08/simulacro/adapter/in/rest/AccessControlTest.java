package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.unicauca.lisw2t2g08.simulacro.application.FakeQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.MutableClock;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.Questions;

/**
 * SCRUM-60: cada rol accede solo a lo que le corresponde. Recorre todos los endpoints de
 * simulacros, estadísticas y reportes con los cinco roles y sin token, y comprueba tanto el código
 * de respuesta como que un intento rechazado no cambia ningún dato.
 *
 * <p>La matriz es la fuente de verdad de la prueba: si se agrega un endpoint hay que agregarlo
 * aquí, y quedará obligado a declarar quién puede usarlo.
 */
@SpringBootTest(properties = {
        "simulacro.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=" + TestTokens.SECRET,
        "simulacro.performance.min-answered=2"})
@AutoConfigureMockMvc
@Import(SimulacroControllerTest.TestBanco.class)
class AccessControlTest {

    private static final List<String> ROLES =
            List.of("ESTUDIANTE", "DOCENTE", "ADMINISTRADOR", "AUTOR_PREGUNTAS", "REVISOR");
    private static final Set<String> STUDENT = Set.of("ESTUDIANTE");
    private static final Set<String> REPORTS = Set.of("DOCENTE", "ADMINISTRADOR");

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeQuestionBankClient bank;
    @Autowired
    private Clock clock;
    @Autowired
    private Connection connection;

    private String simulacroId;
    private String questionId;

    @BeforeEach
    void seed() throws Exception {
        PerformanceControllerTest.wipe(connection);
        ((MutableClock) clock).set(Instant.now());
        bank.published.clear();
        bank.published.addAll(Questions.many(10, "Lectura", "Tema", DifficultyLevel.MEDIA));
        bank.failWith = null;
        newSimulacro(); // el de «ana»: en curso y con una respuesta
    }

    /** Crea un simulacro de «ana» en curso con la primera pregunta respondida con la opción 1. */
    private void newSimulacro() throws Exception {
        String auth = TestTokens.bearer("ana", "ESTUDIANTE");
        String body = mvc.perform(post("/simulacros").header("Authorization", auth)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andReturn().getResponse().getContentAsString();
        simulacroId = JsonPath.read(body, "$.id");
        questionId = JsonPath.read(body, "$.questions[0].id");
        mvc.perform(put("/simulacros/" + simulacroId + "/respuestas/" + questionId).header("Authorization", auth)
                .contentType(MediaType.APPLICATION_JSON).content("{\"option\":1}"));
    }

    /** Un endpoint a probar: cómo se llama, qué roles lo usan y qué responde cuando se permite. */
    private record Endpoint(String name, Function<String, MockHttpServletRequestBuilder> request,
                            Set<String> allowedRoles, int okStatus, boolean ownedByAna) {
    }

    private List<Endpoint> endpoints() {
        String id = simulacroId;
        String question = questionId;
        return List.of(
                new Endpoint("POST /simulacros",
                        auth -> post("/simulacros").header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":2}"),
                        STUDENT, 201, false),
                new Endpoint("GET /simulacros", auth -> get("/simulacros").header("Authorization", auth),
                        STUDENT, 200, false),
                new Endpoint("GET /simulacros/{id}",
                        auth -> get("/simulacros/" + id).header("Authorization", auth), STUDENT, 200, true),
                new Endpoint("PUT /simulacros/{id}/respuestas/{q}",
                        auth -> put("/simulacros/" + id + "/respuestas/" + question).header("Authorization", auth)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"option\":3}"),
                        STUDENT, 200, true),
                new Endpoint("POST /simulacros/{id}/enviar",
                        auth -> post("/simulacros/" + id + "/enviar").header("Authorization", auth),
                        STUDENT, 200, true),
                new Endpoint("GET /estadisticas/mias",
                        auth -> get("/estadisticas/mias").header("Authorization", auth), STUDENT, 200, false),
                new Endpoint("GET /estadisticas/mias/competencias",
                        auth -> get("/estadisticas/mias/competencias").header("Authorization", auth),
                        STUDENT, 200, false),
                new Endpoint("GET /estadisticas/mias/desglose",
                        auth -> get("/estadisticas/mias/desglose?por=tema").header("Authorization", auth),
                        STUDENT, 200, false),
                new Endpoint("GET /reportes/estudiantes",
                        auth -> get("/reportes/estudiantes").header("Authorization", auth), REPORTS, 200, false),
                new Endpoint("GET /reportes/estudiantes/{login}",
                        auth -> get("/reportes/estudiantes/ana").header("Authorization", auth), REPORTS, 200, false),
                new Endpoint("GET /reportes/competencias",
                        auth -> get("/reportes/competencias").header("Authorization", auth), REPORTS, 200, false));
    }

    private int statusOf(Endpoint endpoint, String authorization) throws Exception {
        return mvc.perform(endpoint.request().apply(authorization)).andReturn().getResponse().getStatus();
    }

    /** Foto del estado guardado: simulacros, estado, calificación y respuestas. */
    private String snapshot() throws Exception {
        StringBuilder out = new StringBuilder();
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT s.id, s.status, s.submitted_at, q.question_id, q.selected_index"
                     + " FROM simulacros s JOIN simulacro_questions q ON q.simulacro_id = s.id"
                     + " ORDER BY s.id, q.position")) {
            while (rs.next()) {
                out.append(rs.getString(1)).append('|').append(rs.getString(2)).append('|')
                        .append(rs.getString(3)).append('|').append(rs.getString(4)).append('|')
                        .append(rs.getString(5)).append('\n');
            }
        }
        return out.toString();
    }

    @Test
    void sinHaberIniciadoSesionNingunaFuncionResponde() throws Exception {
        List<String> failures = new ArrayList<>();
        for (Endpoint endpoint : endpoints()) {
            // encabezado Authorization vacío (la ausencia total del encabezado ya la prueba SimulacroControllerTest)
            int sinToken = statusOf(endpoint, "");
            int tokenFalso = statusOf(endpoint, "Bearer esto.no-es-un-token");
            if (sinToken != 401 || tokenFalso != 401) {
                failures.add(endpoint.name() + " -> sin token " + sinToken + ", token falso " + tokenFalso);
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void cadaRolUsaSoloLasFuncionesQueLeCorresponden() throws Exception {
        List<String> failures = new ArrayList<>();
        for (Endpoint endpoint : endpoints()) {
            for (String role : ROLES) {
                if (endpoint.allowedRoles().contains(role)) {
                    continue; // los permitidos se prueban aparte: pueden cambiar el estado
                }
                int status = statusOf(endpoint, TestTokens.bearer("ana", role));
                if (status != 403) {
                    failures.add(endpoint.name() + " con rol " + role + " -> " + status + " (se esperaba 403)");
                }
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void cadaRolPermitidoSiPuedeUsarSuFuncion() throws Exception {
        List<String> failures = new ArrayList<>();
        for (Endpoint endpoint : endpoints()) {
            for (String role : endpoint.allowedRoles()) {
                newSimulacro(); // uno en curso para cada intento: «enviar» cierra el simulacro
                Endpoint fresh = endpoints().stream().filter(e -> e.name().equals(endpoint.name())).findFirst().orElseThrow();
                int status = statusOf(fresh, TestTokens.bearer("ana", role));
                if (status != endpoint.okStatus()) {
                    failures.add(endpoint.name() + " con rol " + role + " -> " + status
                            + " (se esperaba " + endpoint.okStatus() + ")");
                }
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void unEstudianteNoUsaLosSimulacrosDeOtroEstudiante() throws Exception {
        List<String> failures = new ArrayList<>();
        for (Endpoint endpoint : endpoints()) {
            if (!endpoint.ownedByAna()) {
                continue;
            }
            int status = statusOf(endpoint, TestTokens.bearer("beto", "ESTUDIANTE"));
            if (status != 403) {
                failures.add(endpoint.name() + " con otro estudiante -> " + status + " (se esperaba 403)");
            }
        }
        assertEquals(List.of(), failures);
    }

    @Test
    void unEstudianteNoVeLosReportesNiLosResultadosDeOtros() throws Exception {
        for (String path : List.of("/reportes/estudiantes", "/reportes/estudiantes/ana", "/reportes/competencias",
                "/reportes/estudiantes/beto")) {
            assertEquals(403, mvc.perform(get(path).header("Authorization", TestTokens.bearer("ana", "ESTUDIANTE")))
                    .andReturn().getResponse().getStatus(), path);
        }
    }

    @Test
    void autoresYRevisoresNoVenResultadosDeEstudiantes() throws Exception {
        for (String role : List.of("AUTOR_PREGUNTAS", "REVISOR")) {
            for (String path : List.of("/simulacros", "/simulacros/" + simulacroId, "/estadisticas/mias",
                    "/estadisticas/mias/competencias", "/reportes/estudiantes", "/reportes/estudiantes/ana",
                    "/reportes/competencias")) {
                assertEquals(403, mvc.perform(get(path).header("Authorization", TestTokens.bearer("ana", role)))
                        .andReturn().getResponse().getStatus(), role + " " + path);
            }
        }
    }

    @Test
    void unIntentoNoPermitidoNoCambiaNingunDato() throws Exception {
        String before = snapshot();
        List<String> failures = new ArrayList<>();

        for (Endpoint endpoint : endpoints()) {
            for (String role : ROLES) {
                if (!endpoint.allowedRoles().contains(role)) {
                    statusOf(endpoint, TestTokens.bearer("ana", role));
                }
            }
            statusOf(endpoint, ""); // sin token
            if (endpoint.ownedByAna()) {
                statusOf(endpoint, TestTokens.bearer("beto", "ESTUDIANTE")); // otro estudiante
            }
        }

        if (!before.equals(snapshot())) {
            failures.add("los intentos rechazados modificaron datos:\nantes:\n" + before + "después:\n" + snapshot());
        }
        assertEquals(List.of(), failures);
    }
}

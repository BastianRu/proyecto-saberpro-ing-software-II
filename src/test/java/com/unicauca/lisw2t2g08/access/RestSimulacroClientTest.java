package com.unicauca.lisw2t2g08.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroStatus;
import com.unicauca.lisw2t2g08.domain.SimulacroSummary;
import com.unicauca.lisw2t2g08.service.ServiceUnavailableException;

/** RestSimulacroClient contra un servidor falso que imita el contrato de simulacro-service. */
class RestSimulacroClientTest {

    private static final String IN_PROGRESS = """
            {"id":"S-1","student":"ana","status":"EN_CURSO","createdAt":"2026-12-06T10:00:00Z",
             "deadline":"2026-12-06T11:00:00Z","timeLimitSeconds":3600,"remainingSeconds":3590,"quantity":2,
             "filter":{"competence":"Lectura"},
             "questions":[
               {"id":"P-001","name":"Agregados","context":"Ctx","statement":"¿Que es?",
                "options":["A","B","C","D","E"],"competence":"Lectura","topic":"DDD","difficulty":"MEDIA"},
               {"id":"P-002","name":"Otra","context":"Ctx2","statement":"¿Y esto?","options":["A","B","C","D","E"],
                "selectedOption":3}]}""";

    private static final String GRADED = """
            {"id":"S-1","student":"ana","status":"CALIFICADO","createdAt":"2026-12-06T10:00:00Z",
             "deadline":"2026-12-06T11:00:00Z","timeLimitSeconds":3600,"remainingSeconds":0,"quantity":2,
             "filter":{},"submittedAt":"2026-12-06T10:30:00Z","score":{"correct":1,"total":2,"percentage":50.0},
             "questions":[
               {"id":"P-001","options":["A","B"],"selectedOption":0,"correct":true,"correctOption":0},
               {"id":"P-002","options":["A","B"],"selectedOption":1,"correct":false,"correctOption":0}]}""";

    private FakeHttpService server;
    private CurrentSession session;
    private RestSimulacroClient client;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = new FakeHttpService();
        session = new CurrentSession();
        session.set(new Session("ana", Role.ESTUDIANTE, "tok.ana"));
        client = new RestSimulacroClient(server.url(), session);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void generarEnviaLosFiltrosYLaCantidadConElToken() throws Exception {
        server.reply("POST", "/simulacros", 201, IN_PROGRESS);

        Simulacro s = client.generate("Lectura", "DDD", DifficultyLevel.MEDIA, 2);

        FakeHttpService.Request request = server.last();
        assertEquals("Bearer tok.ana", request.authorization());
        assertEquals("Lectura", json.readTree(request.body()).path("competence").asText());
        assertEquals("DDD", json.readTree(request.body()).path("topic").asText());
        assertEquals("MEDIA", json.readTree(request.body()).path("difficulty").asText());
        assertEquals(2, json.readTree(request.body()).path("quantity").asInt());
        assertEquals("S-1", s.id());
    }

    @Test
    void generarOmiteLosFiltrosVaciosONulos() throws Exception {
        server.reply("POST", "/simulacros", 201, IN_PROGRESS);

        client.generate("  ", null, null, 5);

        var body = json.readTree(server.last().body());
        assertFalse(body.has("competence"));
        assertFalse(body.has("topic"));
        assertFalse(body.has("difficulty"));
        assertEquals(5, body.path("quantity").asInt());
    }

    @Test
    void elSimulacroEnCursoNoTraeLaOpcionCorrectaYTraeElTiempoQueQueda() {
        server.reply("POST", "/simulacros", 201, IN_PROGRESS);

        Simulacro s = client.generate(null, null, null, 2);

        assertEquals(SimulacroStatus.EN_CURSO, s.status());
        assertEquals(3590, s.remainingSeconds());
        assertEquals(Instant.parse("2026-12-06T11:00:00Z"), s.deadline());
        assertEquals("Lectura", s.filter().competence());
        assertNull(s.filter().topic());
        assertNull(s.score());
        assertEquals(2, s.questions().size());
        Simulacro.Question first = s.questions().get(0);
        assertEquals(5, first.options().size());
        assertNull(first.selectedOption());
        assertNull(first.correct());
        assertNull(first.correctOption());
        assertEquals(3, s.questions().get(1).selectedOption());
    }

    @Test
    void elSimulacroCalificadoTraePuntajeYAciertos() {
        server.reply("POST", "/simulacros/S-1/enviar", 200, GRADED);

        Simulacro s = client.submit("S-1");

        assertEquals(SimulacroStatus.CALIFICADO, s.status());
        assertEquals(new Simulacro.Score(1, 2, 50.0), s.score());
        assertTrue(s.questions().get(0).correct());
        assertFalse(s.questions().get(1).correct());
        assertEquals(0, s.questions().get(1).correctOption());
        assertEquals(Instant.parse("2026-12-06T10:30:00Z"), s.submittedAt());
    }

    @Test
    void responderEnviaElIndiceDeLaOpcionPorPut() throws Exception {
        server.reply("PUT", "/simulacros/S-1/respuestas/P-001", 200, IN_PROGRESS);

        client.answer("S-1", "P-001", 2);

        assertEquals("PUT", server.last().method());
        assertEquals(2, json.readTree(server.last().body()).path("option").asInt());
    }

    @Test
    void elHistorialTraduceCadaFila() {
        server.reply("GET", "/simulacros", 200, """
                [{"id":"S-2","status":"CALIFICADO","createdAt":"2026-12-06T12:00:00Z","filter":{"difficulty":"ALTA"},
                  "quantity":3,"score":{"correct":3,"total":3,"percentage":100.0},"submittedAt":"2026-12-06T12:20:00Z"},
                 {"id":"S-1","status":"EN_CURSO","createdAt":"2026-12-06T10:00:00Z","filter":{},"quantity":2}]""");

        List<SimulacroSummary> history = client.history();

        assertEquals(List.of("S-2", "S-1"), history.stream().map(SimulacroSummary::id).toList());
        assertEquals(100.0, history.get(0).score().percentage());
        assertEquals("dificultad: ALTA", history.get(0).filter().describe());
        assertNull(history.get(1).score());
        assertEquals("Sin filtros", history.get(1).filter().describe());
    }

    @Test
    void elDetallePideElSimulacroPorSuId() {
        server.reply("GET", "/simulacros/S-1", 200, IN_PROGRESS);

        assertEquals("S-1", client.get("S-1").id());
    }

    @Test
    void siNoHayPreguntasSuficientesElMensajeDelServicioLlegaTalCual() {
        server.reply("POST", "/simulacros", 422,
                "{\"message\":\"Solo hay 3 preguntas publicadas\",\"errors\":[],\"requested\":5,\"available\":3}");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> client.generate(null, null, null, 5));

        assertEquals("Solo hay 3 preguntas publicadas", e.getMessage());
    }

    @Test
    void unSimulacroYaCalificadoSeRechazaConElMensajeDelServicio() {
        server.reply("PUT", "/simulacros/S-1/respuestas/P-001", 409, "{\"message\":\"El simulacro ya fue calificado\"}");

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> client.answer("S-1", "P-001", 0));

        assertEquals("El simulacro ya fue calificado", e.getMessage());
    }

    @Test
    void otroRolEsRechazadoConElMensajeDelServicio() {
        server.reply("GET", "/simulacros", 403, "{\"message\":\"Solo un estudiante usa simulacros\"}");

        assertEquals("Solo un estudiante usa simulacros", assertThrows(IllegalStateException.class, client::history).getMessage());
    }

    @Test
    void cuandoElBancoNoRespondeElServicioDice503() {
        server.reply("POST", "/simulacros", 503, "{\"message\":\"El Banco no responde\"}");

        assertThrows(ServiceUnavailableException.class, () -> client.generate(null, null, null, 2));
    }

    @Test
    void sinSesionNoSeEnviaNingunaPeticion() {
        session.clear();

        assertThrows(IllegalStateException.class, client::history);
        assertTrue(server.requests().isEmpty());
    }

    @Test
    void conElServicioCaidoSeAvisa() {
        server.close();

        assertThrows(ServiceUnavailableException.class, client::history);
    }

    @Test
    void unIdConCaracteresEspecialesSeCodifica() {
        server.reply("GET", "/simulacros/a%20b%2Fc", 200, IN_PROGRESS);

        client.get("a b/c");

        assertEquals("/simulacros/a%20b%2Fc", server.last().pathAndQuery());
    }
}

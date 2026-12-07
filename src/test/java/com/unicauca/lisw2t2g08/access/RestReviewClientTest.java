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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.domain.CriterionRating;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.Review;
import com.unicauca.lisw2t2g08.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.domain.ReviewFormat;
import com.unicauca.lisw2t2g08.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.ServiceUnavailableException;

/** RestReviewClient contra un servidor falso que imita el contrato de revision-service. */
class RestReviewClientTest {

    private static final String PENDING = """
            {"id":7,"questionId":"P-001","requestedBy":"ana","requestedAt":"2026-12-06T10:00:00.5Z",
             "status":"PENDIENTE","reviewer":null,"startedAt":null,"decision":null,"observations":null,"completedAt":null}""";

    private static final String COMPLETED = """
            {"id":7,"questionId":"P-001","requestedBy":"ana","requestedAt":"2026-12-06T10:00:00Z","status":"COMPLETADA",
             "reviewer":"rev","startedAt":"2026-12-06T10:05:00Z","decision":"APROBAR","observations":"Bien",
             "completedAt":"2026-12-06T10:20:00Z",
             "evaluation":[{"criterion":"CLARIDAD","label":"Claridad de la pregunta","rating":5,"observations":"Clara"},
                           {"criterion":"DISTRACTORES","label":"Credibilidad de los distractores","rating":4}]}""";

    private FakeHttpService server;
    private CurrentSession session;
    private RestReviewClient client;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        server = new FakeHttpService();
        session = new CurrentSession();
        session.set(new Session("rev", Role.REVISOR, "tok.rev"));
        client = new RestReviewClient(server.url(), session);
    }

    @AfterEach
    void tearDown() {
        server.close();
    }

    @Test
    void listarTraduceLasRevisionesYAceptaCamposAusentes() {
        server.reply("GET", "/revisiones?status=PENDIENTE", 200, "[" + PENDING + "]");

        List<Review> reviews = client.list(ReviewStatus.PENDIENTE);

        assertEquals(1, reviews.size());
        Review r = reviews.get(0);
        assertEquals(7, r.id());
        assertEquals("P-001", r.questionId());
        assertEquals(ReviewStatus.PENDIENTE, r.status());
        assertNull(r.reviewer());
        assertNull(r.decision());
        assertEquals(Instant.parse("2026-12-06T10:00:00.5Z"), r.requestedAt());
        assertTrue(r.evaluation().isEmpty());
        assertEquals("Bearer tok.rev", server.last().authorization());
    }

    @Test
    void sinFiltroTraeTodasLasRevisiones() {
        server.reply("GET", "/revisiones", 200, "[]");

        assertTrue(client.list(null).isEmpty());
        assertEquals("/revisiones", server.last().pathAndQuery());
    }

    @Test
    void elFormatoSeArmaConLoQueDiceElServicio() {
        server.reply("GET", "/revisiones/formato", 200, """
                {"minRating":1,"maxRating":5,"criteria":[
                  {"criterion":"CLARIDAD","label":"Claridad de la pregunta"},
                  {"criterion":"CORRECCION_CONCEPTUAL","label":"Corrección conceptual"}]}""");

        ReviewFormat format = client.format();

        assertEquals(1, format.minRating());
        assertEquals(5, format.maxRating());
        assertEquals(List.of(new ReviewFormat.Criterion("CLARIDAD", "Claridad de la pregunta"),
                new ReviewFormat.Criterion("CORRECCION_CONCEPTUAL", "Corrección conceptual")), format.criteria());
    }

    @Test
    void tomarEnviaUnPostSinCuerpoYDevuelveLaRevisionEnCurso() {
        server.reply("POST", "/revisiones/7/tomar", 200, PENDING.replace("\"PENDIENTE\"", "\"EN_CURSO\"")
                .replace("\"reviewer\":null", "\"reviewer\":\"rev\""));

        Review taken = client.take(7);

        assertEquals(ReviewStatus.EN_CURSO, taken.status());
        assertEquals("rev", taken.reviewer());
        assertEquals("POST", server.last().method());
        assertEquals("", server.last().body());
    }

    @Test
    void elDictamenEnviaLaDecisionLasObservacionesYUnaValoracionPorCriterio() throws Exception {
        server.reply("POST", "/revisiones/7/dictamen", 200, COMPLETED);

        Review done = client.submitVerdict(7, ReviewDecision.APROBAR, "Bien",
                List.of(CriterionRating.of("CLARIDAD", 5, "Clara"), CriterionRating.of("DISTRACTORES", 4, "  ")));

        JsonNode sent = json.readTree(server.last().body());
        assertEquals("APROBAR", sent.get("decision").asText());
        assertEquals("Bien", sent.get("observations").asText());
        assertEquals(2, sent.get("evaluation").size());
        assertEquals("CLARIDAD", sent.get("evaluation").get(0).get("criterion").asText());
        assertEquals(5, sent.get("evaluation").get(0).get("rating").asInt());
        assertEquals("Clara", sent.get("evaluation").get(0).get("observations").asText());
        assertFalse(sent.get("evaluation").get(1).has("observations"), "una observacion en blanco no se envia");
        assertEquals(ReviewDecision.APROBAR, done.decision());
        assertEquals(2, done.evaluation().size());
        assertEquals("Claridad de la pregunta", done.evaluation().get(0).label());
        assertNull(done.evaluation().get(1).observations());
    }

    @Test
    void elHistorialDeUnaPreguntaTraeSuFormatoDiligenciado() {
        server.reply("GET", "/revisiones/preguntas/P-001", 200, "[" + COMPLETED + "]");

        List<Review> history = client.historyOf("P-001");

        assertEquals(ReviewStatus.COMPLETADA, history.get(0).status());
        assertEquals(4, history.get(0).evaluation().get(1).rating());
    }

    @Test
    void losRechazosDelServicioLlegaronComoMensajeLegible() {
        server.reply("POST", "/revisiones/7/tomar", 409, "{\"message\":\"La revisión ya fue tomada\"}")
                .reply("POST", "/revisiones/8/tomar", 403, "{\"message\":\"No puede revisar su propia pregunta\"}")
                .reply("POST", "/revisiones/7/dictamen", 400, "{\"message\":\"Falta la valoración del criterio CLARIDAD\"}")
                .reply("POST", "/revisiones/9/dictamen", 503, "{\"message\":\"El Banco no responde\"}");

        assertEquals("La revisión ya fue tomada",
                assertThrows(IllegalStateException.class, () -> client.take(7)).getMessage());
        assertEquals("No puede revisar su propia pregunta",
                assertThrows(IllegalStateException.class, () -> client.take(8)).getMessage());
        assertEquals("Falta la valoración del criterio CLARIDAD", assertThrows(IllegalArgumentException.class,
                () -> client.submitVerdict(7, ReviewDecision.RECHAZAR, "x", List.of())).getMessage());
        assertEquals("El Banco no responde", assertThrows(ServiceUnavailableException.class,
                () -> client.submitVerdict(9, ReviewDecision.APROBAR, "", List.of())).getMessage());
    }

    @Test
    void sinSesionNoSeHaceNingunaPeticion() {
        session.clear();

        assertThrows(IllegalStateException.class, () -> client.list(null));
        assertTrue(server.requests().isEmpty());
    }

    // ---- HU05.2: asignar revisores

    private static final String ASSIGNED = """
            {"id":7,"questionId":"P-001","requestedBy":"ana","requestedAt":"2026-12-06T10:00:00Z","status":"PENDIENTE",
             "assignments":[{"reviewer":"beto","assignedBy":"admin","assignedAt":"2026-12-06T10:05:00Z"},
                            {"reviewer":"carla","assignedBy":"admin","assignedAt":"2026-12-06T10:06:00Z"}]}""";

    @Test
    void lasAsignacionesSeTraducenConQuienYCuando() {
        server.reply("GET", "/revisiones?status=PENDIENTE", 200, "[" + ASSIGNED + "]");

        Review r = client.list(ReviewStatus.PENDIENTE).get(0);

        assertEquals(2, r.assignments().size());
        assertEquals(new com.unicauca.lisw2t2g08.domain.Assignment("beto", "admin", Instant.parse("2026-12-06T10:05:00Z")),
                r.assignments().get(0));
        assertTrue(r.isAssignedTo("carla"));
        assertFalse(r.isAssignedTo("ana"));
    }

    @Test
    void unaRevisionSinAsignacionesTraeUnaListaVacia() {
        server.reply("GET", "/revisiones?status=PENDIENTE", 200, "[" + PENDING + "]");

        assertTrue(client.list(ReviewStatus.PENDIENTE).get(0).assignments().isEmpty());
    }

    @Test
    void asignarEnviaElRevisorYDevuelveLaRevisionConSusAsignaciones() throws Exception {
        server.reply("POST", "/revisiones/7/asignaciones", 201, ASSIGNED);
        session.set(new Session("admin", Role.ADMINISTRADOR, "tok.admin"));

        Review r = client.assign(7, "beto");

        assertEquals("Bearer tok.admin", server.last().authorization());
        assertEquals("beto", json.readTree(server.last().body()).path("reviewer").asText());
        assertEquals(2, r.assignments().size());
    }

    @Test
    void asignarAQuienNoEsRevisorSeRechazaConElMensajeDelServicio() {
        server.reply("POST", "/revisiones/7/asignaciones", 400,
                "{\"message\":\"Solo se pueden asignar personas con rol REVISOR (doc es DOCENTE)\"}");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> client.assign(7, "doc"));

        assertEquals("Solo se pueden asignar personas con rol REVISOR (doc es DOCENTE)", e.getMessage());
    }

    @Test
    void siNoEsAdministradorElServicioResponde403() {
        server.reply("POST", "/revisiones/7/asignaciones", 403, "{\"message\":\"Solo un ADMINISTRADOR puede asignar revisores\"}");

        assertEquals("Solo un ADMINISTRADOR puede asignar revisores",
                assertThrows(IllegalStateException.class, () -> client.assign(7, "beto")).getMessage());
    }

    @Test
    void lasRevisionesAsignadasAMiPidenElFiltroAssignedToMe() {
        server.reply("GET", "/revisiones?assignedToMe=true&status=PENDIENTE", 200, "[" + ASSIGNED + "]");
        server.reply("GET", "/revisiones?assignedToMe=true", 200, "[]");

        assertEquals(1, client.listAssignedToMe(ReviewStatus.PENDIENTE).size());
        assertEquals(0, client.listAssignedToMe(null).size());
        assertEquals("/revisiones?assignedToMe=true", server.last().pathAndQuery());
    }
}


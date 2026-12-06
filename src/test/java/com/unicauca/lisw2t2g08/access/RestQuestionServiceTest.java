package com.unicauca.lisw2t2g08.access;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Question;
import com.unicauca.lisw2t2g08.domain.QuestionCriteria;
import com.unicauca.lisw2t2g08.domain.QuestionDraft;
import com.unicauca.lisw2t2g08.domain.QuestionState;
import com.unicauca.lisw2t2g08.domain.QuestionStateChange;
import com.unicauca.lisw2t2g08.domain.QuestionStatistics;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.ServiceUnavailableException;
import com.unicauca.lisw2t2g08.service.ValidationException;

/**
 * RestQuestionService contra servidores falsos de banco-service y auditoria-service: comprueba
 * tanto lo que el cliente envia (ruta, token, JSON) como la traduccion de las respuestas.
 */
class RestQuestionServiceTest {

    private static final String QUESTION_JSON = """
            {"id":"P-001","name":"Pregunta sobre DDD","context":"Contexto suficientemente largo para la prueba",
             "directQuestion":"¿Que es un agregado?","options":["Uno","Dos","Tres","Cuatro","Cinco"],"correctIndex":2,
             "justification":"Porque si","bibliography":"Evans","competence":"Diseño","topic":"DDD","subtopic":"Agregados",
             "difficulty":"MEDIA","state":"BORRADOR","stateLabel":"Borrador","allowedTransitions":["PENDIENTE_REVISION"]}""";

    private FakeHttpService banco;
    private FakeHttpService auditoria;
    private CurrentSession session;
    private RestQuestionService service;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() throws IOException {
        banco = new FakeHttpService();
        auditoria = new FakeHttpService();
        session = new CurrentSession();
        session.set(new Session("ana", Role.AUTOR_PREGUNTAS, "tok.en"));
        service = new RestQuestionService(banco.url(), auditoria.url(), session);
    }

    @AfterEach
    void tearDown() {
        banco.close();
        auditoria.close();
    }

    private static QuestionDraft draft() {
        QuestionDraft draft = new QuestionDraft();
        draft.setName("Pregunta sobre DDD");
        draft.setContext("Contexto suficientemente largo para la prueba");
        draft.setDirectQuestion("¿Que es un agregado?");
        draft.setOptions(List.of("Uno", "Dos", "Tres", "Cuatro", "Cinco"));
        draft.setCorrectIndex(2);
        draft.setJustification("Porque si");
        draft.setBibliography("Evans");
        draft.setCompetence("Diseño");
        draft.setTopic("DDD");
        draft.setSubtopic("Agregados");
        draft.setDifficulty(DifficultyLevel.MEDIA);
        return draft;
    }

    // ---- lectura

    @Test
    void listarTraduceElJsonDelBancoYEnviaElToken() {
        banco.reply("GET", "/preguntas", 200, "[" + QUESTION_JSON + "]");

        List<Question> questions = service.listQuestions();

        assertEquals(1, questions.size());
        Question q = questions.get(0);
        assertEquals("P-001", q.getId());
        assertEquals("¿Que es un agregado?", q.getStatement());
        assertEquals(2, q.getDistractors().getCorrectIndex());
        assertEquals(DifficultyLevel.MEDIA, q.getDifficulty());
        assertEquals(QuestionState.BORRADOR, q.getState());
        assertEquals("Bearer tok.en", banco.last().authorization());
    }

    @Test
    void laBusquedaSoloEnviaLosFiltrosInformadosYCodificados() {
        banco.reply("GET", "/preguntas?text=%C3%A9tica%20y%20ley&competence=Dise%C3%B1o&state=BORRADOR&difficulty=ALTA",
                200, "[]");

        service.searchQuestions(new QuestionCriteria().withText("ética y ley").withCompetence("Diseño")
                .withState(QuestionState.BORRADOR).withDifficulty(DifficultyLevel.ALTA).withTopic("  "));

        assertEquals("/preguntas?text=%C3%A9tica%20y%20ley&competence=Dise%C3%B1o&state=BORRADOR&difficulty=ALTA",
                banco.last().pathAndQuery());
    }

    @Test
    void buscarSinFiltrosNoAgregaConsulta() {
        banco.reply("GET", "/preguntas", 200, "[]");

        assertTrue(service.searchQuestions(new QuestionCriteria()).isEmpty());
        assertEquals("/preguntas", banco.last().pathAndQuery());
    }

    @Test
    void buscarPorIdDevuelveLaPreguntaOVacioSiNoExiste() {
        banco.reply("GET", "/preguntas/P-001", 200, QUESTION_JSON)
                .reply("GET", "/preguntas/P-404", 404, "{\"message\":\"no existe\"}");

        assertEquals("P-001", service.findById("P-001").orElseThrow().getId());
        assertEquals(Optional.empty(), service.findById("P-404"));
        assertEquals(Optional.empty(), service.findById(" "));
        assertEquals(2, banco.requests().size(), "un id en blanco no genera peticion");
    }

    @Test
    void lasEstadisticasSalenDelConteoPorEstado() {
        banco.reply("GET", "/preguntas/estadisticas", 200, """
                {"total":4,"byState":{"BORRADOR":{"count":3,"percentage":75.0},"PUBLICADA":{"count":1,"percentage":25.0}}}""");

        QuestionStatistics stats = service.getStatistics();

        assertEquals(4, stats.getTotal());
        assertEquals(3, stats.getCount(QuestionState.BORRADOR));
        assertEquals(1, stats.getCount(QuestionState.PUBLICADA));
        assertEquals(0, stats.getCount(QuestionState.ARCHIVADA));
    }

    // ---- escritura

    @Test
    void crearEnviaElBorradorComoJsonNotificaYDevuelveLaPregunta() throws Exception {
        banco.reply("POST", "/preguntas", 201, QUESTION_JSON)
                .reply("GET", "/preguntas/estadisticas", 200, "{\"total\":1,\"byState\":{\"BORRADOR\":{\"count\":1}}}");
        List<Object> notified = new ArrayList<>();
        service.addObserver(notified::add);

        Question created = service.createQuestion(draft());

        assertEquals("P-001", created.getId());
        JsonNode sent = json.readTree(banco.requests().get(0).body());
        assertEquals("¿Que es un agregado?", sent.get("directQuestion").asText());
        assertEquals(5, sent.get("options").size());
        assertEquals(2, sent.get("correctIndex").asInt());
        assertEquals("MEDIA", sent.get("difficulty").asText());
        assertEquals(1, notified.size(), "las vistas observadoras reciben las estadisticas nuevas");
        assertEquals(1, ((QuestionStatistics) notified.get(0)).getCount(QuestionState.BORRADOR));
    }

    @Test
    void unBorradorQueElBancoRechazaLanzaValidationExceptionConSusErrores() {
        banco.reply("POST", "/preguntas", 422,
                "{\"message\":\"La pregunta no supera la validación estructural\",\"errors\":[\"RF-08: falta contexto\",\"RF-09: sin signo\"]}");

        ValidationException e = assertThrows(ValidationException.class, () -> service.createQuestion(draft()));

        assertEquals(List.of("RF-08: falta contexto", "RF-09: sin signo"), e.getErrors());
    }

    @Test
    void actualizarUsaPutYTraduceLosConflictos() {
        banco.reply("PUT", "/preguntas/P-001", 200, QUESTION_JSON)
                .reply("PUT", "/preguntas/P-002", 409, "{\"message\":\"Solo se modifica en Borrador\"}")
                .reply("PUT", "/preguntas/P-003", 404, "{\"message\":\"x\"}")
                .reply("GET", "/preguntas/estadisticas", 200, "{\"total\":0,\"byState\":{}}");

        assertEquals("P-001", service.updateQuestion("P-001", draft()).getId());
        assertEquals("Solo se modifica en Borrador",
                assertThrows(IllegalStateException.class, () -> service.updateQuestion("P-002", draft())).getMessage());
        assertEquals("La pregunta no existe en el banco",
                assertThrows(IllegalStateException.class, () -> service.updateQuestion("P-003", draft())).getMessage());
    }

    @Test
    void cambiarEstadoEnviaElEstadoDestinoYNoElUsuario() throws Exception {
        banco.reply("PATCH", "/preguntas/P-001/estado", 200, QUESTION_JSON)
                .reply("GET", "/preguntas/estadisticas", 200, "{\"total\":0,\"byState\":{}}");

        boolean changed = service.changeState("P-001", QuestionState.PENDIENTE_REVISION, "otro-usuario");

        assertTrue(changed);
        JsonNode sent = json.readTree(banco.requests().get(0).body());
        assertEquals("PENDIENTE_REVISION", sent.get("state").asText());
        assertFalse(sent.has("username"), "el usuario lo toma el Banco del token, no de lo que diga el cliente");
    }

    @Test
    void cambiarEstadoDeUnaPreguntaInexistenteDevuelveFalse() {
        banco.reply("PATCH", "/preguntas/P-404/estado", 404, "{\"message\":\"no existe\"}");

        assertFalse(service.changeState("P-404", QuestionState.PENDIENTE_REVISION, "ana"));
    }

    @Test
    void unaTransicionOUnRolNoPermitidosMuestranElMensajeDelServicio() {
        banco.reply("PATCH", "/preguntas/P-001/estado", 409, "{\"message\":\"Transición no permitida\"}")
                .reply("PATCH", "/preguntas/P-002/estado", 403, "{\"message\":\"El rol DOCENTE no tiene permisos\"}");

        assertEquals("Transición no permitida", assertThrows(IllegalStateException.class,
                () -> service.changeState("P-001", QuestionState.PUBLICADA, "ana")).getMessage());
        assertEquals("El rol DOCENTE no tiene permisos", assertThrows(IllegalStateException.class,
                () -> service.changeState("P-002", QuestionState.PUBLICADA, "ana")).getMessage());
    }

    // ---- historial (auditoria-service)

    @Test
    void elHistorialSaleDeAuditoriaYLaCreacionSeMuestraComoAlta() {
        auditoria.reply("GET", "/auditoria/preguntas/P-001", 200, """
                [{"eventId":"e1","eventType":"question.created","previousState":null,"newState":null,
                  "username":"ana","occurredAt":"2026-12-06T10:00:00Z"},
                 {"eventId":"e2","eventType":"question.state-changed","previousState":"BORRADOR",
                  "newState":"PENDIENTE_REVISION","username":"ana","occurredAt":"2026-12-06T11:30:00.123456Z"}]""");

        List<QuestionStateChange> history = service.stateHistory("P-001");

        assertEquals(2, history.size());
        assertNull(history.get(0).getFromState());
        assertEquals(QuestionState.BORRADOR, history.get(0).getToState());
        assertEquals("ana", history.get(0).getUsername());
        assertEquals(QuestionState.BORRADOR, history.get(1).getFromState());
        assertEquals(QuestionState.PENDIENTE_REVISION, history.get(1).getToState());
        assertEquals("Bearer tok.en", auditoria.last().authorization());
        assertTrue(banco.requests().isEmpty(), "el historial no se pide al Banco");
    }

    @Test
    void sinRegistrosElHistorialEsUnaListaVacia() {
        auditoria.reply("GET", "/auditoria/preguntas/P-001", 200, "[]");

        assertTrue(service.stateHistory("P-001").isEmpty());
    }

    // ---- sesion y disponibilidad

    @Test
    void sinSesionNoSeHaceNingunaPeticion() {
        session.clear();

        assertThrows(IllegalStateException.class, () -> service.listQuestions());
        assertTrue(banco.requests().isEmpty());
    }

    @Test
    void alCerrarSesionLaPeticionSiguienteYaNoLlevaToken() {
        banco.reply("GET", "/preguntas", 200, "[]");
        service.listQuestions();
        session.clear();

        assertThrows(IllegalStateException.class, () -> service.listQuestions());
        assertEquals(1, banco.requests().size());
    }

    @Test
    void unTokenVencidoPideIniciarSesionDeNuevo() {
        banco.reply("GET", "/preguntas", 401, "");

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> service.listQuestions());

        assertTrue(e.getMessage().contains("inicia sesion"));
    }

    @Test
    void siElServicioNoRespondeSeLanzaServiceUnavailableException() {
        banco.close();

        ServiceUnavailableException e = assertThrows(ServiceUnavailableException.class, () -> service.listQuestions());

        assertTrue(e.getMessage().contains("el servicio de preguntas"));
        assertTrue(e instanceof IllegalStateException, "las vistas ya capturan IllegalStateException");
    }
}

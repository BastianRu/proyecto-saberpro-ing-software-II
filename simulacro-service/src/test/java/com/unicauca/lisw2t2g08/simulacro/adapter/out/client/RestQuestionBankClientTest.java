package com.unicauca.lisw2t2g08.simulacro.adapter.out.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/** RestQuestionBankClient contra un servidor HTTP falso del JDK que imita el contrato del Banco. */
class RestQuestionBankClientTest {

    private static final String PUBLISHED_1 = "{\"id\":\"P-001\",\"name\":\"Uno\",\"context\":\"Contexto\","
            + "\"directQuestion\":\"¿Cuál?\",\"options\":[\"A\",\"B\",\"C\",\"D\",\"E\"],\"correctIndex\":3,"
            + "\"justification\":\"secreto\",\"competence\":\"Lectura crítica\",\"topic\":\"Inferencias\","
            + "\"difficulty\":\"ALTA\",\"state\":\"PUBLICADA\"}";

    private HttpServer server;
    private RestQuestionBankClient client;
    private final AtomicReference<String> auth = new AtomicReference<>();
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> path = new AtomicReference<>();
    private final AtomicReference<String> query = new AtomicReference<>();

    private void respond(int status, String responseBody) {
        try {
            server.removeContext("/preguntas"); // permite reconfigurar la respuesta dentro de una misma prueba
        } catch (IllegalArgumentException noPreviousContext) {
            // primera configuración: no hay nada que quitar
        }
        server.createContext("/preguntas", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            method.set(exchange.getRequestMethod());
            path.set(exchange.getRequestURI().getPath());
            query.set(exchange.getRequestURI().getRawQuery());
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        client = new RestQuestionBankClient("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void pideLasPublicadasConElTokenDelEstudiante() {
        respond(200, "[]");

        client.findPublished(SimulacroFilter.none(), "tok.sig");

        assertEquals("GET", method.get());
        assertEquals("/preguntas", path.get());
        assertEquals("Bearer tok.sig", auth.get());
        assertEquals("state=PUBLICADA", query.get());
    }

    @Test
    void enviaLosFiltrosCodificadosEnLaConsulta() {
        respond(200, "[]");

        client.findPublished(new SimulacroFilter("Lectura crítica", "Inferencias & más", DifficultyLevel.ALTA), "t");

        String decoded = URLDecoder.decode(query.get(), StandardCharsets.UTF_8);
        assertTrue(decoded.contains("competence=Lectura crítica"));
        assertTrue(decoded.contains("topic=Inferencias & más"));
        assertTrue(decoded.contains("difficulty=ALTA"));
        assertTrue(query.get().contains("topic=Inferencias+%26+m%C3%A1s"), "el & del tema no debe cortar el query");
    }

    @Test
    void traduceLaRespuestaAObjetosDeDominio() {
        respond(200, "[" + PUBLISHED_1 + "]");

        List<ExamQuestion> questions = client.findPublished(SimulacroFilter.none(), "t");

        assertEquals(1, questions.size());
        ExamQuestion q = questions.get(0);
        assertEquals("P-001", q.id());
        assertEquals("¿Cuál?", q.statement());
        assertEquals(List.of("A", "B", "C", "D", "E"), q.options());
        assertEquals(3, q.correctIndex());
        assertEquals("Lectura crítica", q.competence());
        assertEquals(DifficultyLevel.ALTA, q.difficulty());
    }

    @Test
    void ignoraLasQueNoEstanPublicadasAunqueElBancoLasEnvie() {
        respond(200, "[" + PUBLISHED_1 + "," + PUBLISHED_1.replace("P-001", "P-002").replace("PUBLICADA", "BORRADOR") + "]");

        List<ExamQuestion> questions = client.findPublished(SimulacroFilter.none(), "t");

        assertEquals(List.of("P-001"), questions.stream().map(ExamQuestion::id).toList());
    }

    @Test
    void unaPreguntaMalFormadaSeOmiteSinImpedirLasDemas() {
        String malFormada = "{\"id\":\"P-009\",\"directQuestion\":\"¿?\",\"options\":[\"solo una\"],"
                + "\"correctIndex\":0,\"state\":\"PUBLICADA\"}";
        respond(200, "[" + malFormada + "," + PUBLISHED_1 + "]");

        List<ExamQuestion> questions = client.findPublished(SimulacroFilter.none(), "t");

        assertEquals(List.of("P-001"), questions.stream().map(ExamQuestion::id).toList());
    }

    @Test
    void unaDificultadDesconocidaQuedaSinNivelEnVezDeFallar() {
        respond(200, "[" + PUBLISHED_1.replace("ALTA", "EXTREMA") + "]");

        assertNull(client.findPublished(SimulacroFilter.none(), "t").get(0).difficulty());
    }

    @Test
    void unaRespuestaQueNoEsUnaListaEsIndisponibilidad() {
        respond(200, "{\"message\":\"raro\"}");
        assertThrows(QuestionBankUnavailableException.class, () -> client.findPublished(SimulacroFilter.none(), "t"));
    }

    @Test
    void unaRespuestaQueNoEsJsonEsIndisponibilidad() {
        respond(200, "<html>");
        assertThrows(QuestionBankUnavailableException.class, () -> client.findPublished(SimulacroFilter.none(), "t"));
    }

    @Test
    void cualquierEstadoDistintoDe200EsIndisponibilidad() {
        for (int status : new int[] {401, 403, 404, 500}) {
            respond(status, "{}");
            assertThrows(QuestionBankUnavailableException.class,
                    () -> client.findPublished(SimulacroFilter.none(), "t"), "HTTP " + status);
        }
    }

    @Test
    void bancoCaidoEsIndisponibilidad() {
        server.stop(0);
        assertThrows(QuestionBankUnavailableException.class, () -> client.findPublished(SimulacroFilter.none(), "t"));
    }
}

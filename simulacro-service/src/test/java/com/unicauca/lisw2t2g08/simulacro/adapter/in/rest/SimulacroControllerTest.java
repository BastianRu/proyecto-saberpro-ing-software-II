package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.unicauca.lisw2t2g08.simulacro.application.FakeQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.MutableClock;
import com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.Questions;

/** Contrato REST completo, con SQLite en memoria y el Banco reemplazado por un doble. */
@SpringBootTest(properties = {
        "simulacro.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=secreto-de-prueba-0123456789"})
@AutoConfigureMockMvc
@Import(SimulacroControllerTest.TestBanco.class)
class SimulacroControllerTest {

    @TestConfiguration
    static class TestBanco {
        @Bean
        @Primary
        FakeQuestionBankClient fakeBank() {
            return new FakeQuestionBankClient();
        }

        // Reloj controlable: reemplaza al real para simular que pasa el tiempo máximo del simulacro
        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeQuestionBankClient bank;
    @Autowired
    private Clock clock;

    @BeforeEach
    void reset() {
        ((MutableClock) clock).set(Instant.now());
        bank.published.clear();
        bank.published.addAll(Questions.many(10, "Lectura crítica", "Inferencias", DifficultyLevel.MEDIA));
        bank.calls.clear();
        bank.failWith = null;
    }

    private static String bearer(String login, String role) throws Exception {
        String payload = login + "|" + role + "|" + LocalDateTime.now(ZoneOffset.UTC).plusHours(3); // vigente aunque el reloj de prueba avance más de 1 hora
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secreto-de-prueba-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return "Bearer " + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    private org.springframework.test.web.servlet.ResultActions generate(String role, String body) throws Exception {
        return mvc.perform(post("/simulacros").header("Authorization", bearer("ana", role))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(post("/simulacros").contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conUnTokenManipuladoEs401() throws Exception {
        mvc.perform(post("/simulacros").header("Authorization", bearer("ana", "ESTUDIANTE") + "x")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":3}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void unEstudianteGeneraYRecibeElSimulacroSinLaClave() throws Exception {
        generate("ESTUDIANTE", "{\"quantity\":4}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.student").value("ana"))
                .andExpect(jsonPath("$.quantity").value(4))
                .andExpect(jsonPath("$.timeLimitSeconds").value(3600))
                .andExpect(jsonPath("$.questions.length()").value(4))
                .andExpect(jsonPath("$.questions[0].options.length()").value(5))
                // la clave y la justificación no deben salir hacia el estudiante
                .andExpect(jsonPath("$.questions[0]", not(hasKey("correctIndex"))))
                .andExpect(jsonPath("$.questions[0]", not(hasKey("justification"))));
    }

    @Test
    void conFiltrosLosDevuelveEnLaRespuesta() throws Exception {
        generate("ESTUDIANTE", "{\"competence\":\"lectura crítica\",\"difficulty\":\"media\",\"quantity\":2}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.filter.competence").value("lectura crítica"))
                .andExpect(jsonPath("$.filter.difficulty").value("MEDIA"));
    }

    @Test
    void unDocenteNoPuedeGenerarEs403() throws Exception {
        generate("DOCENTE", "{\"quantity\":3}").andExpect(status().isForbidden());
    }

    @Test
    void siNoHaySuficientesEs422ConLasCantidades() throws Exception {
        generate("ESTUDIANTE", "{\"quantity\":50}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.requested").value(50))
                .andExpect(jsonPath("$.available").value(10));
    }

    @Test
    void sinCantidadEs400() throws Exception {
        generate("ESTUDIANTE", "{}").andExpect(status().isBadRequest());
    }

    @Test
    void cantidadCeroONegativaEs400() throws Exception {
        generate("ESTUDIANTE", "{\"quantity\":0}").andExpect(status().isBadRequest());
        generate("ESTUDIANTE", "{\"quantity\":-2}").andExpect(status().isBadRequest());
    }

    @Test
    void dificultadInvalidaEs400() throws Exception {
        generate("ESTUDIANTE", "{\"difficulty\":\"IMPOSIBLE\",\"quantity\":3}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Dificultad inválida")));
    }

    @Test
    void cuerpoMalFormadoEs400() throws Exception {
        generate("ESTUDIANTE", "{no es json").andExpect(status().isBadRequest());
    }

    @Test
    void siElBancoNoRespondeEs503() throws Exception {
        bank.failWith = new QuestionBankUnavailableException("No se pudo contactar el Banco", null);

        generate("ESTUDIANTE", "{\"quantity\":3}").andExpect(status().isServiceUnavailable());
    }

    // ---- HU06.2: resolver y calificar

    private static String bearerOf(String login) throws Exception {
        return bearer(login, "ESTUDIANTE");
    }

    // Genera un simulacro de 4 preguntas (la opción correcta de todas es la 2) y devuelve su id
    private String newSimulacro(String login) throws Exception {
        String body = mvc.perform(post("/simulacros").header("Authorization", bearerOf(login))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"quantity\":4}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("id").asText();
    }

    private String questionId(String id, int index) throws Exception {
        String body = mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("ana")))
                .andReturn().getResponse().getContentAsString();
        return new com.fasterxml.jackson.databind.ObjectMapper().readTree(body).get("questions").get(index).get("id").asText();
    }

    private org.springframework.test.web.servlet.ResultActions answer(String login, String id, String question, String json)
            throws Exception {
        return mvc.perform(put("/simulacros/" + id + "/respuestas/" + question).header("Authorization", bearerOf(login))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void alGenerarVeElTiempoQueQuedaYEstaEnCurso() throws Exception {
        generate("ESTUDIANTE", "{\"quantity\":4}")
                .andExpect(jsonPath("$.status").value("EN_CURSO"))
                .andExpect(jsonPath("$.remainingSeconds").value(3600))
                .andExpect(jsonPath("$.score").doesNotExist());
    }

    @Test
    void mientrasSeResuelveElTiempoRestanteDisminuye() throws Exception {
        String id = newSimulacro("ana");
        ((MutableClock) clock).advance(Duration.ofMinutes(15));

        mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("ana")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_CURSO"))
                .andExpect(jsonPath("$.remainingSeconds").value(2700));
    }

    @Test
    void responderMuestraLaOpcionMarcadaSinRevelarLaClave() throws Exception {
        String id = newSimulacro("ana");
        String q = questionId(id, 0);

        answer("ana", id, q, "{\"option\":1}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].selectedOption").value(1))
                .andExpect(jsonPath("$.questions[0]", not(hasKey("correctOption"))))
                .andExpect(jsonPath("$.questions[0]", not(hasKey("correct"))))
                .andExpect(jsonPath("$.questions[1]", not(hasKey("selectedOption"))));
    }

    @Test
    void enviarCalificaYMuestraPuntajeAciertosYClave() throws Exception {
        String id = newSimulacro("ana");
        answer("ana", id, questionId(id, 0), "{\"option\":2}"); // acierta
        answer("ana", id, questionId(id, 1), "{\"option\":4}"); // falla
        // las otras dos quedan sin responder

        mvc.perform(post("/simulacros/" + id + "/enviar").header("Authorization", bearerOf("ana")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALIFICADO"))
                .andExpect(jsonPath("$.remainingSeconds").value(0))
                .andExpect(jsonPath("$.score.correct").value(1))
                .andExpect(jsonPath("$.score.total").value(4))
                .andExpect(jsonPath("$.score.percentage").value(25.0))
                .andExpect(jsonPath("$.questions[0].correct").value(true))
                .andExpect(jsonPath("$.questions[1].correct").value(false))
                .andExpect(jsonPath("$.questions[1].selectedOption").value(4))
                .andExpect(jsonPath("$.questions[1].correctOption").value(2))
                .andExpect(jsonPath("$.questions[2].correct").value(false))
                .andExpect(jsonPath("$.questions[2]", not(hasKey("selectedOption"))));
    }

    @Test
    void unSimulacroCalificadoNoSePuedeModificarEs409() throws Exception {
        String id = newSimulacro("ana");
        String q = questionId(id, 0);
        mvc.perform(post("/simulacros/" + id + "/enviar").header("Authorization", bearerOf("ana")))
                .andExpect(status().isOk());

        answer("ana", id, q, "{\"option\":2}").andExpect(status().isConflict());
        mvc.perform(post("/simulacros/" + id + "/enviar").header("Authorization", bearerOf("ana")))
                .andExpect(status().isConflict());
    }

    @Test
    void alAgotarseElTiempoSeCalificaSolaAlConsultar() throws Exception {
        String id = newSimulacro("ana");
        answer("ana", id, questionId(id, 0), "{\"option\":2}");
        ((MutableClock) clock).advance(Duration.ofMinutes(61));

        mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("ana")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CALIFICADO"))
                .andExpect(jsonPath("$.score.correct").value(1))
                .andExpect(jsonPath("$.remainingSeconds").value(0));
    }

    @Test
    void responderTardeEs409YLaRespuestaNoCuenta() throws Exception {
        String id = newSimulacro("ana");
        String q = questionId(id, 0);
        ((MutableClock) clock).advance(Duration.ofMinutes(61));

        answer("ana", id, q, "{\"option\":2}").andExpect(status().isConflict());

        mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("ana")))
                .andExpect(jsonPath("$.score.correct").value(0));
    }

    @Test
    void otroEstudianteNoPuedeVerNiResolverElSimulacroEs403() throws Exception {
        String id = newSimulacro("ana");
        String q = questionId(id, 0);

        mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("beto"))).andExpect(status().isForbidden());
        answer("beto", id, q, "{\"option\":2}").andExpect(status().isForbidden());
        mvc.perform(post("/simulacros/" + id + "/enviar").header("Authorization", bearerOf("beto")))
                .andExpect(status().isForbidden());

        // el intento ajeno no cambió nada
        mvc.perform(get("/simulacros/" + id).header("Authorization", bearerOf("ana")))
                .andExpect(jsonPath("$.status").value("EN_CURSO"))
                .andExpect(jsonPath("$.questions[0]", not(hasKey("selectedOption"))));
    }

    @Test
    void docenteYAutorNoPuedenResolverEs403() throws Exception {
        String id = newSimulacro("ana");

        for (String role : new String[] {"DOCENTE", "AUTOR_PREGUNTAS", "REVISOR", "ADMINISTRADOR"}) {
            mvc.perform(get("/simulacros/" + id).header("Authorization", bearer("ana", role)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void simulacroInexistenteEs404() throws Exception {
        mvc.perform(get("/simulacros/no-existe").header("Authorization", bearerOf("ana")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/simulacros/no-existe/enviar").header("Authorization", bearerOf("ana")))
                .andExpect(status().isNotFound());
    }

    @Test
    void sinTokenLasOperacionesNuevasSon401() throws Exception {
        mvc.perform(get("/simulacros/x")).andExpect(status().isUnauthorized());
        mvc.perform(post("/simulacros/x/enviar")).andExpect(status().isUnauthorized());
        mvc.perform(put("/simulacros/x/respuestas/P-001").contentType(MediaType.APPLICATION_JSON)
                .content("{\"option\":1}")).andExpect(status().isUnauthorized());
    }

    @Test
    void respuestasInvalidasSon400() throws Exception {
        String id = newSimulacro("ana");
        String q = questionId(id, 0);

        answer("ana", id, q, "{\"option\":9}").andExpect(status().isBadRequest());
        answer("ana", id, q, "{\"option\":-1}").andExpect(status().isBadRequest());
        answer("ana", id, q, "{}").andExpect(status().isBadRequest());
        answer("ana", id, "P-999", "{\"option\":1}").andExpect(status().isBadRequest());
        answer("ana", id, q, "no es json").andExpect(status().isBadRequest());
    }
}

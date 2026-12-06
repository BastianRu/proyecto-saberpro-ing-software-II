package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private FakeQuestionBankClient bank;

    @BeforeEach
    void reset() {
        bank.published.clear();
        bank.published.addAll(Questions.many(10, "Lectura crítica", "Inferencias", DifficultyLevel.MEDIA));
        bank.calls.clear();
        bank.failWith = null;
    }

    private static String bearer(String login, String role) throws Exception {
        String payload = login + "|" + role + "|" + LocalDateTime.now(ZoneOffset.UTC).plusHours(1);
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
}

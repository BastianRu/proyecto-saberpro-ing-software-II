package com.unicauca.lisw2t2g08.revision.adapter.in.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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

import com.unicauca.lisw2t2g08.revision.application.port.in.QuestionStateMessage;
import com.unicauca.lisw2t2g08.revision.domain.Evaluations;
import com.unicauca.lisw2t2g08.revision.application.BancoRejectedException;
import com.unicauca.lisw2t2g08.revision.application.FakeBancoClient;
import com.unicauca.lisw2t2g08.revision.application.port.out.IBancoClient;
import com.unicauca.lisw2t2g08.revision.application.ReviewService;

/** Contrato REST completo, con SQLite en memoria y el Banco reemplazado por un doble. */
@SpringBootTest(properties = {
        "revision.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=secreto-de-prueba-0123456789",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
@Import(ReviewControllerTest.TestBanco.class)
class ReviewControllerTest {

    @TestConfiguration
    static class TestBanco {
        @Bean
        @Primary
        FakeBancoClient fakeBanco() {
            return new FakeBancoClient();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ReviewService service;
    @Autowired
    private FakeBancoClient banco;

    private static int sequence = 0;

    @BeforeEach
    void reset() {
        banco.calls.clear();
        banco.failWith = null;
    }

    private static String bearer(String login, String role) throws Exception {
        String payload = login + "|" + role + "|" + LocalDateTime.now(ZoneOffset.UTC).plusHours(1);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secreto-de-prueba-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return "Bearer " + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    // Crea una revisión pendiente como lo haría el evento del Banco y devuelve su id
    private long pendingReview(String question) {
        service.onQuestionStateChanged(new QuestionStateMessage("ev-" + (++sequence), question,
                "BORRADOR", "PENDIENTE_REVISION", "ana", Instant.now()));
        return service.historyOf(question).get(0).getId();
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(get("/revisiones")).andExpect(status().isUnauthorized());
    }

    @Test
    void flujoCompletoTomarYAprobar() throws Exception {
        long id = pendingReview("P-100");

        mvc.perform(get("/revisiones").param("status", "PENDIENTE").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk());
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_CURSO"))
                .andExpect(jsonPath("$.reviewer").value("beto"));
        mvc.perform(post("/revisiones/" + id + "/dictamen").header("Authorization", bearer("beto", "REVISOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"APROBAR\",\"evaluation\":" + Evaluations.JSON + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADA"))
                .andExpect(jsonPath("$.decision").value("APROBAR"));

        org.junit.jupiter.api.Assertions.assertEquals("EN_REVISION", banco.calls.get(0).targetState());
        org.junit.jupiter.api.Assertions.assertEquals("APROBADA", banco.calls.get(1).targetState());
    }

    @Test
    void rechazarSinObservacionesEs400() throws Exception {
        long id = pendingReview("P-101");
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")));

        mvc.perform(post("/revisiones/" + id + "/dictamen").header("Authorization", bearer("beto", "REVISOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"RECHAZAR\",\"evaluation\":" + Evaluations.JSON + "}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unDocenteNoPuedeTomarEs403() throws Exception {
        long id = pendingReview("P-102");
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("doc", "DOCENTE")))
                .andExpect(status().isForbidden());
    }

    @Test
    void elAutorNoPuedeRevisarSuPreguntaEs403() throws Exception {
        long id = pendingReview("P-103");
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("ana", "REVISOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tomarDosVecesEs409() throws Exception {
        long id = pendingReview("P-104");
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk());
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("carla", "REVISOR")))
                .andExpect(status().isConflict());
    }

    @Test
    void siElBancoRechazaLaTransicionEs409ConSuMensaje() throws Exception {
        long id = pendingReview("P-105");
        banco.failWith = new BancoRejectedException("Transicion no permitida de Borrador a En revisión");

        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Transicion no permitida de Borrador a En revisión"));
    }

    @Test
    void revisionInexistenteEs404() throws Exception {
        mvc.perform(get("/revisiones/99999").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isNotFound());
    }

    @Test
    void historialPorPregunta() throws Exception {
        pendingReview("P-106");
        mvc.perform(get("/revisiones/preguntas/P-106").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].questionId").value("P-106"));
    }

    @Test
    void estadoInvalidoEnElFiltroEs400() throws Exception {
        mvc.perform(get("/revisiones").param("status", "XYZ").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isBadRequest());
    }

    // ---- HU05.3: formato de evaluación

    private long inProgressReview(String question) throws Exception {
        long id = pendingReview(question);
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk());
        banco.calls.clear();
        return id;
    }

    private org.springframework.test.web.servlet.ResultActions verdict(long id, String body) throws Exception {
        return mvc.perform(post("/revisiones/" + id + "/dictamen").header("Authorization", bearer("beto", "REVISOR"))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void elFormatoPublicaLosCriteriosYLaEscala() throws Exception {
        mvc.perform(get("/revisiones/formato").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.minRating").value(1))
                .andExpect(jsonPath("$.maxRating").value(5))
                .andExpect(jsonPath("$.criteria.length()").value(4))
                .andExpect(jsonPath("$.criteria[0].criterion").value("CLARIDAD"))
                .andExpect(jsonPath("$.criteria[1].criterion").value("DISTRACTORES"))
                .andExpect(jsonPath("$.criteria[2].criterion").value("COHERENCIA"))
                .andExpect(jsonPath("$.criteria[3].criterion").value("CORRECCION_CONCEPTUAL"))
                .andExpect(jsonPath("$.criteria[0].label").value("Claridad de la pregunta"));
    }

    @Test
    void sinFormatoNoSeApruebaEs400YElBancoNoSeEntera() throws Exception {
        long id = inProgressReview("P-200");

        verdict(id, "{\"decision\":\"APROBAR\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("formato de evaluación")));

        org.junit.jupiter.api.Assertions.assertTrue(banco.calls.isEmpty());
        mvc.perform(get("/revisiones/" + id).header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(jsonPath("$.status").value("EN_CURSO"));
    }

    @Test
    void sinFormatoNoSeRechazaEs400() throws Exception {
        long id = inProgressReview("P-201");

        verdict(id, "{\"decision\":\"RECHAZAR\",\"observations\":\"Mal\"}").andExpect(status().isBadRequest());

        org.junit.jupiter.api.Assertions.assertTrue(banco.calls.isEmpty());
    }

    @Test
    void unFormatoIncompletoEs400YDiceQueCriterioFalta() throws Exception {
        long id = inProgressReview("P-202");

        verdict(id, "{\"decision\":\"APROBAR\",\"evaluation\":[{\"criterion\":\"CLARIDAD\",\"rating\":5}]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("DISTRACTORES")));

        org.junit.jupiter.api.Assertions.assertTrue(banco.calls.isEmpty());
    }

    @Test
    void unaValoracionFueraDeEscalaOSinPuntajeEs400() throws Exception {
        long id = inProgressReview("P-203");
        String outOfRange = Evaluations.JSON.replace("\"CLARIDAD\",\"rating\":4", "\"CLARIDAD\",\"rating\":9");
        String noRating = Evaluations.JSON.replace("\"CLARIDAD\",\"rating\":4", "\"CLARIDAD\"");
        String unknownCriterion = Evaluations.JSON.replace("CLARIDAD", "ORTOGRAFIA");

        for (String evaluation : new String[] {outOfRange, noRating, unknownCriterion}) {
            verdict(id, "{\"decision\":\"APROBAR\",\"evaluation\":" + evaluation + "}")
                    .andExpect(status().isBadRequest());
        }
        org.junit.jupiter.api.Assertions.assertTrue(banco.calls.isEmpty());
    }

    @Test
    void rechazarSigueExigiendoObservacionesConElFormatoCompleto() throws Exception {
        long id = inProgressReview("P-204");

        verdict(id, "{\"decision\":\"RECHAZAR\",\"evaluation\":" + Evaluations.JSON + "}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void elFormatoDiligenciadoQuedaEnLaRespuestaYEnElHistorialDeLaPregunta() throws Exception {
        long id = inProgressReview("P-205");
        String evaluation = "[{\"criterion\":\"CLARIDAD\",\"rating\":2,\"observations\":\"Ambigua\"},"
                + "{\"criterion\":\"DISTRACTORES\",\"rating\":4},"
                + "{\"criterion\":\"COHERENCIA\",\"rating\":3},"
                + "{\"criterion\":\"CORRECCION_CONCEPTUAL\",\"rating\":5}]";

        verdict(id, "{\"decision\":\"RECHAZAR\",\"observations\":\"Reformular\",\"evaluation\":" + evaluation + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETADA"))
                .andExpect(jsonPath("$.evaluation.length()").value(4))
                .andExpect(jsonPath("$.evaluation[0].criterion").value("CLARIDAD"))
                .andExpect(jsonPath("$.evaluation[0].rating").value(2))
                .andExpect(jsonPath("$.evaluation[0].observations").value("Ambigua"));

        mvc.perform(get("/revisiones/preguntas/P-205").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].evaluation.length()").value(4))
                .andExpect(jsonPath("$[0].evaluation[3].criterion").value("CORRECCION_CONCEPTUAL"))
                .andExpect(jsonPath("$[0].evaluation[3].rating").value(5))
                // la observación de un criterio sin comentario no sale
                .andExpect(jsonPath("$[0].evaluation[1]", org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.hasKey("observations"))));
    }

    @Test
    void unaRevisionSinCompletarNoMuestraFormato() throws Exception {
        long id = pendingReview("P-206");

        mvc.perform(get("/revisiones/" + id).header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasKey("evaluation"))))
                // el resto de campos nulos sigue saliendo como antes
                .andExpect(jsonPath("$", org.hamcrest.Matchers.hasKey("reviewer")));
    }

    @Test
    void sinTokenElFormatoTambienEs401() throws Exception {
        mvc.perform(get("/revisiones/formato")).andExpect(status().isUnauthorized());
    }
}

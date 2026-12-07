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
import com.unicauca.lisw2t2g08.revision.application.FakeUserDirectory;
import com.unicauca.lisw2t2g08.revision.application.UserDirectoryUnavailableException;
import com.unicauca.lisw2t2g08.revision.application.port.out.IUserDirectory;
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

        @Bean
        @Primary
        FakeUserDirectory fakeUsers() {
            return new FakeUserDirectory();
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ReviewService service;
    @Autowired
    private FakeBancoClient banco;
    @Autowired
    private FakeUserDirectory users;

    private static int sequence = 0;

    @BeforeEach
    void reset() {
        banco.calls.clear();
        banco.failWith = null;
        users.clear();
        users.add("beto", "REVISOR", true).add("carla", "REVISOR", true).add("ana", "REVISOR", true)
                .add("doc", "DOCENTE", true).add("dormido", "REVISOR", false);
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

    // ---- HU05.2: asignar revisores

    private org.springframework.test.web.servlet.ResultActions assign(long id, String who, String asLogin, String asRole)
            throws Exception {
        return mvc.perform(post("/revisiones/" + id + "/asignaciones").header("Authorization", bearer(asLogin, asRole))
                .contentType(MediaType.APPLICATION_JSON).content("{\"reviewer\":\"" + who + "\"}"));
    }

    @Test
    void elAdministradorAsignaUnRevisorYLaRespuestaDiceQuienYCuando() throws Exception {
        long id = pendingReview("H52-00");

        assign(id, "beto", "admin", "ADMINISTRADOR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignments.length()").value(1))
                .andExpect(jsonPath("$.assignments[0].reviewer").value("beto"))
                .andExpect(jsonPath("$.assignments[0].assignedBy").value("admin"))
                .andExpect(jsonPath("$.assignments[0].assignedAt").exists());
    }

    @Test
    void unaRevisionPuedeTenerVariosRevisoresAsignados() throws Exception {
        long id = pendingReview("H52-01");

        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isCreated());
        assign(id, "carla", "admin", "ADMINISTRADOR").andExpect(status().isCreated())
                .andExpect(jsonPath("$.assignments.length()").value(2));
    }

    @Test
    void soloElAdministradorAsignaEs403ParaLosDemasRoles() throws Exception {
        long id = pendingReview("H52-02");

        for (String role : new String[] {"REVISOR", "DOCENTE", "AUTOR_PREGUNTAS", "ESTUDIANTE"}) {
            assign(id, "beto", "otro", role).andExpect(status().isForbidden());
        }
        mvc.perform(get("/revisiones/" + id).header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(jsonPath("$.assignments.length()").value(0));
    }

    @Test
    void sinTokenNoSeAsignaEs401() throws Exception {
        long id = pendingReview("H52-03");
        mvc.perform(post("/revisiones/" + id + "/asignaciones").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reviewer\":\"beto\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void soloSeAsignanRevisoresEs400ConElMotivo() throws Exception {
        long id = pendingReview("H52-04");

        assign(id, "doc", "admin", "ADMINISTRADOR").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("REVISOR")));
        assign(id, "fantasma", "admin", "ADMINISTRADOR").andExpect(status().isBadRequest());
        assign(id, "dormido", "admin", "ADMINISTRADOR").andExpect(status().isBadRequest());
    }

    @Test
    void noSeAsignaAQuienEnvioLaPreguntaEs400() throws Exception {
        long id = pendingReview("H52-05"); // la envió ana

        assign(id, "ana", "admin", "ADMINISTRADOR").andExpect(status().isBadRequest());
    }

    @Test
    void asignarDosVecesAlMismoRevisorEs409() throws Exception {
        long id = pendingReview("H52-06");
        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isCreated());

        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isConflict());
    }

    @Test
    void asignarEnUnaRevisionYaTomadaEs409() throws Exception {
        long id = pendingReview("H52-07");
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk());

        assign(id, "carla", "admin", "ADMINISTRADOR").andExpect(status().isConflict());
    }

    @Test
    void asignarEnUnaRevisionInexistenteEs404() throws Exception {
        assign(99999, "beto", "admin", "ADMINISTRADOR").andExpect(status().isNotFound());
    }

    @Test
    void sinCuerpoValidoEs400() throws Exception {
        long id = pendingReview("H52-08");
        mvc.perform(post("/revisiones/" + id + "/asignaciones").header("Authorization", bearer("admin", "ADMINISTRADOR"))
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test
    void siAuthNoRespondeEs503YNoSeAsignaNada() throws Exception {
        long id = pendingReview("H52-09");
        users.failWith = new UserDirectoryUnavailableException("No se pudo contactar el servicio de usuarios", null);

        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isServiceUnavailable());
        users.failWith = null;
        mvc.perform(get("/revisiones/" + id).header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(jsonPath("$.assignments.length()").value(0));
    }

    @Test
    void conRevisoresAsignadosSoloEllosPuedenTomarla() throws Exception {
        long id = pendingReview("H52-10");
        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isCreated());

        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("carla", "REVISOR")))
                .andExpect(status().isForbidden());
        org.junit.jupiter.api.Assertions.assertTrue(banco.calls.isEmpty());
        mvc.perform(post("/revisiones/" + id + "/tomar").header("Authorization", bearer("beto", "REVISOR")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reviewer").value("beto"));
    }

    @Test
    void cadaRevisorVeSoloLasRevisionesAsignadasConAssignedToMe() throws Exception {
        users.add("dora", "REVISOR", true).add("elena", "REVISOR", true); // propios: la base se comparte entre pruebas
        long mine = pendingReview("H52-211");
        long other = pendingReview("H52-212");
        pendingReview("H52-213");
        assign(mine, "dora", "admin", "ADMINISTRADOR").andExpect(status().isCreated());
        assign(other, "elena", "admin", "ADMINISTRADOR").andExpect(status().isCreated());

        mvc.perform(get("/revisiones").param("assignedToMe", "true").header("Authorization", bearer("dora", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].questionId").value("H52-211"));
        mvc.perform(get("/revisiones").param("assignedToMe", "true").param("status", "COMPLETADA")
                        .header("Authorization", bearer("dora", "REVISOR")))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void elListadoSinFiltroSigueMostrandoTodasLasRevisiones() throws Exception {
        long id = pendingReview("H52-14");
        assign(id, "beto", "admin", "ADMINISTRADOR").andExpect(status().isCreated());

        mvc.perform(get("/revisiones").param("status", "PENDIENTE").header("Authorization", bearer("carla", "REVISOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.questionId=='H52-14')].assignments[0].reviewer").value("beto"));
    }
}

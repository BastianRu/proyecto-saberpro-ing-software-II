package com.unicauca.lisw2t2g08.auditoria.adapter.in.rest;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import com.unicauca.lisw2t2g08.auditoria.application.AuditService;
import com.unicauca.lisw2t2g08.auditoria.application.UserAuditService;
import com.unicauca.lisw2t2g08.auditoria.application.port.in.LoginEventMessage;
import com.unicauca.lisw2t2g08.auditoria.application.port.in.QuestionEventMessage;

/** SCRUM-62: consulta por usuario de punta a punta (HTTP, filtro de token, SQLite en memoria). */
@SpringBootTest(properties = {
        "auditoria.db.url=jdbc:sqlite::memory:",
        "auth.token.secret=secreto-de-prueba-0123456789",
        "spring.rabbitmq.listener.simple.auto-startup=false"})
@AutoConfigureMockMvc
class UserAuditControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserAuditService users;
    @Autowired
    private AuditService questions;

    private static String bearer(String login, String role) throws Exception {
        String payload = login + "|" + role + "|" + LocalDateTime.now(ZoneOffset.UTC).plusHours(1);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("secreto-de-prueba-0123456789".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return "Bearer " + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sinTokenEs401() throws Exception {
        mvc.perform(get("/auditoria/usuarios/rita")).andExpect(status().isUnauthorized());
    }

    @Test
    void cualquierRolQueNoSeaAdministradorRecibe403() throws Exception {
        for (String role : List.of("ESTUDIANTE", "DOCENTE", "AUTOR_PREGUNTAS", "REVISOR")) {
            mvc.perform(get("/auditoria/usuarios/rita").header("Authorization", bearer("rita", role)))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.message").exists());
        }
    }

    @Test
    void elAdministradorVeLosAccesosYLasAccionesDelUsuario() throws Exception {
        users.recordLogin(new LoginEventMessage("w-l1", "wendy", false, "CONTRASENA_INCORRECTA",
                Instant.parse("2026-12-06T09:00:00Z")));
        users.recordLogin(new LoginEventMessage("w-l2", "wendy", true, null, Instant.parse("2026-12-06T09:01:00Z")));
        questions.record("question.state-changed", new QuestionEventMessage("w-e1", "P-9", "PENDIENTE_REVISION",
                "EN_REVISION", "wendy", Instant.parse("2026-12-06T09:05:00Z")));
        questions.record("question.state-changed", new QuestionEventMessage("w-e2", "P-9", "EN_REVISION",
                "RECHAZADA", "wendy", Instant.parse("2026-12-06T09:15:00Z")));

        mvc.perform(get("/auditoria/usuarios/wendy").header("Authorization", bearer("root", "ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("wendy"))
                .andExpect(jsonPath("$.accesses.length()").value(2))
                .andExpect(jsonPath("$.accesses[0].successful").value(false))
                .andExpect(jsonPath("$.accesses[0].reason").value("CONTRASENA_INCORRECTA"))
                .andExpect(jsonPath("$.accesses[0].occurredAt").value("2026-12-06T09:00:00Z"))
                .andExpect(jsonPath("$.accesses[1].successful").value(true))
                .andExpect(jsonPath("$.actions.length()").value(2))
                .andExpect(jsonPath("$.actions[1].newState").value("RECHAZADA"))
                .andExpect(jsonPath("$.actions[1].username").value("wendy"));
    }

    @Test
    void unUsuarioSinRegistrosDevuelveListasVacias() throws Exception {
        mvc.perform(get("/auditoria/usuarios/fantasma").header("Authorization", bearer("root", "ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accesses.length()").value(0))
                .andExpect(jsonPath("$.actions.length()").value(0));
    }
}

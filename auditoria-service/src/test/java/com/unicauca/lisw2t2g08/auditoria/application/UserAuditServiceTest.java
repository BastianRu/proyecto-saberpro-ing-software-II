package com.unicauca.lisw2t2g08.auditoria.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.auditoria.adapter.out.persistence.SQLiteAccessRepository;
import com.unicauca.lisw2t2g08.auditoria.adapter.out.persistence.SQLiteAuditRepository;
import com.unicauca.lisw2t2g08.auditoria.application.port.in.LoginEventMessage;
import com.unicauca.lisw2t2g08.auditoria.application.port.in.QuestionEventMessage;
import com.unicauca.lisw2t2g08.auditoria.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.auditoria.config.AuditConfig;
import com.unicauca.lisw2t2g08.auditoria.domain.ForbiddenOperationException;

/** SCRUM-62: contra SQLite real en memoria, porque la idempotencia depende de la restricción UNIQUE. */
class UserAuditServiceTest {

    private static final AuthenticatedUser ADMIN = new AuthenticatedUser("root", "ADMINISTRADOR", "t");

    private Connection connection;
    private AuditService questions;
    private UserAuditService service;

    @BeforeEach
    void setUp() throws Exception {
        connection = new AuditConfig().connection("jdbc:sqlite::memory:");
        SQLiteAuditRepository audits = new SQLiteAuditRepository(connection);
        questions = new AuditService(audits);
        service = new UserAuditService(new SQLiteAccessRepository(connection), audits);
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    private static LoginEventMessage login(String id, String user, boolean ok, String reason, String at) {
        return new LoginEventMessage(id, user, ok, reason, Instant.parse(at));
    }

    @Test
    void registraUnLoginCorrectoYUnoFallidoConSuFecha() {
        assertTrue(service.recordLogin(login("l1", "ana", true, null, "2026-12-06T10:00:00Z")));
        assertTrue(service.recordLogin(login("l2", "ana", false, "CONTRASENA_INCORRECTA", "2026-12-06T10:05:00Z")));

        var accesses = service.activityOf(ADMIN, "ana").accesses();

        assertEquals(2, accesses.size());
        assertTrue(accesses.get(0).successful());
        assertNull(accesses.get(0).reason());
        assertFalse(accesses.get(1).successful());
        assertEquals("CONTRASENA_INCORRECTA", accesses.get(1).reason());
        assertEquals(Instant.parse("2026-12-06T10:05:00Z"), accesses.get(1).occurredAt());
    }

    @Test
    void elMismoEventoEntregadoDosVecesSeRegistraUnaSolaVez() {
        LoginEventMessage message = login("l1", "ana", true, null, "2026-12-06T10:00:00Z");

        assertTrue(service.recordLogin(message));
        assertFalse(service.recordLogin(message));

        assertEquals(1, service.activityOf(ADMIN, "ana").accesses().size());
    }

    @Test
    void losAccesosSeDevuelvenEnOrdenCronologicoAunqueLleguenDesordenados() {
        service.recordLogin(login("l2", "ana", true, null, "2026-12-06T11:00:00Z"));
        service.recordLogin(login("l1", "ana", false, "USUARIO_INACTIVO", "2026-12-06T10:00:00Z"));

        assertEquals(List.of("l1", "l2"),
                service.activityOf(ADMIN, "ana").accesses().stream().map(a -> a.eventId()).toList());
    }

    @Test
    void laActividadSoloIncluyeAlUsuarioPedido() {
        service.recordLogin(login("l1", "ana", true, null, "2026-12-06T10:00:00Z"));
        service.recordLogin(login("l2", "beto", true, null, "2026-12-06T10:00:00Z"));

        assertEquals(1, service.activityOf(ADMIN, "beto").accesses().size());
        assertTrue(service.activityOf(ADMIN, "nadie").accesses().isEmpty());
    }

    @Test
    void laActividadIncluyeLasAccionesDelRevisorSobrePreguntas() {
        // Tomar y aprobar una pregunta: el Banco publica el cambio de estado con el login de quien actuó
        questions.record("question.state-changed", new QuestionEventMessage("e1", "P-1", "PENDIENTE_REVISION",
                "EN_REVISION", "rita", Instant.parse("2026-12-06T10:00:00Z")));
        questions.record("question.state-changed", new QuestionEventMessage("e2", "P-1", "EN_REVISION",
                "APROBADA", "rita", Instant.parse("2026-12-06T10:10:00Z")));
        questions.record("question.state-changed", new QuestionEventMessage("e3", "P-2", "BORRADOR",
                "PENDIENTE_REVISION", "otro", Instant.parse("2026-12-06T10:20:00Z")));

        var actions = service.activityOf(ADMIN, "rita").actions();

        assertEquals(List.of("EN_REVISION", "APROBADA"), actions.stream().map(a -> a.newState()).toList());
        assertEquals("P-1", actions.get(0).questionId());
    }

    @Test
    void soloUnAdministradorConsultaLaActividadDeUnUsuario() {
        for (String role : List.of("ESTUDIANTE", "DOCENTE", "AUTOR_PREGUNTAS", "REVISOR")) {
            assertThrows(ForbiddenOperationException.class,
                    () -> service.activityOf(new AuthenticatedUser("ana", role, "t"), "ana"), role);
        }
        assertThrows(ForbiddenOperationException.class, () -> service.activityOf(null, "ana"));
    }
}

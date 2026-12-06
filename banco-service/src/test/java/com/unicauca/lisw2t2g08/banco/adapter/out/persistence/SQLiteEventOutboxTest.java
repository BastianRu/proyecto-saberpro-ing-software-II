package com.unicauca.lisw2t2g08.banco.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionStateChangedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.StoredEvent;

/** SCRUM-70: la cola de reenvío contra SQLite real; sin esto, un reinicio con el broker caído perdería los eventos. */
class SQLiteEventOutboxTest {

    private static final Instant AT = Instant.parse("2026-12-06T10:00:00Z");

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    @TempDir
    Path dir;
    private Connection connection;
    private SQLiteEventOutbox outbox;

    @BeforeEach
    void setUp() throws Exception {
        connection = open();
        outbox = new SQLiteEventOutbox(connection, mapper);
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    private Connection open() throws Exception {
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("banco.db"));
        SQLiteEventOutbox.createSchema(c);
        return c;
    }

    private static QuestionCreatedEvent created(String id) {
        return new QuestionCreatedEvent(id, "P-001", "ana", AT);
    }

    @Test
    void empiezaVacia() {
        assertFalse(outbox.hasPending());
        assertTrue(outbox.pending(10).isEmpty());
    }

    @Test
    void guardaYDevuelveLosDosTiposDeEventoSinPerderCampos() {
        outbox.enqueue(created("e1"));
        outbox.enqueue(new QuestionStateChangedEvent("e2", "P-001", "BORRADOR", "PENDIENTE_REVISION", "ana", AT));

        List<StoredEvent> pending = outbox.pending(10);

        assertTrue(outbox.hasPending());
        assertEquals(2, pending.size());
        assertEquals(created("e1"), assertInstanceOf(QuestionCreatedEvent.class, pending.get(0).event()));
        assertEquals(new QuestionStateChangedEvent("e2", "P-001", "BORRADOR", "PENDIENTE_REVISION", "ana", AT),
                assertInstanceOf(QuestionStateChangedEvent.class, pending.get(1).event()));
    }

    @Test
    void losDevuelveEnElOrdenEnQueSeGuardaronYRespetaElLimite() {
        for (String id : List.of("e1", "e2", "e3")) {
            outbox.enqueue(created(id));
        }

        assertEquals(List.of("e1", "e2"), outbox.pending(2).stream().map(s -> s.event().eventId()).toList());
    }

    @Test
    void unEventoEntregadoSaleDeLaCola() {
        outbox.enqueue(created("e1"));
        outbox.enqueue(created("e2"));

        outbox.markDelivered(outbox.pending(10).get(0).id());

        assertEquals(List.of("e2"), outbox.pending(10).stream().map(s -> s.event().eventId()).toList());
    }

    @Test
    void cadaFalloSumaUnIntentoYElEventoSeConserva() {
        outbox.enqueue(created("e1"));
        long id = outbox.pending(1).get(0).id();

        outbox.recordFailure(id, "broker caído");
        outbox.recordFailure(id, "broker caído");

        StoredEvent stored = outbox.pending(1).get(0);
        assertEquals(2, stored.attempts());
        assertEquals("e1", stored.event().eventId());
    }

    @Test
    void losPendientesSobrevivenAUnReinicioDelServicio() throws Exception {
        outbox.enqueue(created("e1"));
        connection.close(); // el proceso cae con el broker todavía apagado

        connection = open(); // arranca de nuevo sobre el mismo archivo
        SQLiteEventOutbox restarted = new SQLiteEventOutbox(connection, mapper);

        assertEquals(List.of("e1"), restarted.pending(10).stream().map(s -> s.event().eventId()).toList());
    }
}

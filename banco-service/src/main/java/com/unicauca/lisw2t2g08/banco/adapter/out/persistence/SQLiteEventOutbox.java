package com.unicauca.lisw2t2g08.banco.adapter.out.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.banco.application.port.out.IEventOutbox;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionStateChangedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.StoredEvent;

/**
 * Implementación JDBC de IEventOutbox. Cada evento se guarda como JSON junto con un nombre de tipo,
 * que es lo que permite reconstruir el record correcto al leerlo. Los métodos son synchronized
 * porque los hilos HTTP y el del scheduler comparten la conexión.
 */
public class SQLiteEventOutbox implements IEventOutbox {

    private static final Map<String, Class<? extends QuestionEvent>> TYPES = Map.of(
            "QuestionCreated", QuestionCreatedEvent.class,
            "QuestionStateChanged", QuestionStateChangedEvent.class);

    private final Connection connection;
    private final ObjectMapper mapper;

    public SQLiteEventOutbox(Connection connection, ObjectMapper mapper) {
        this.connection = connection;
        this.mapper = mapper;
    }

    /** Crea la tabla si no existe. El esquema vive junto al adaptador que lo usa. */
    public static void createSchema(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS pending_events(" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT," +
                    "event_type TEXT NOT NULL," +
                    "payload TEXT NOT NULL," +
                    "attempts INTEGER NOT NULL DEFAULT 0," +
                    "last_error TEXT" +
                    ");");
        }
    }

    @Override
    public synchronized void enqueue(QuestionEvent event) {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO pending_events (event_type, payload) VALUES (?, ?)")) {
            ps.setString(1, typeNameOf(event));
            ps.setString(2, mapper.writeValueAsString(event));
            ps.executeUpdate();
        } catch (SQLException | JsonProcessingException e) {
            throw new RuntimeException("No se pudo guardar el evento " + event.eventId() + " para reenviarlo", e);
        }
    }

    @Override
    public synchronized boolean hasPending() {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT EXISTS (SELECT 1 FROM pending_events)")) {
            return rs.next() && rs.getInt(1) == 1;
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo consultar la cola de eventos pendientes", e);
        }
    }

    @Override
    public synchronized List<StoredEvent> pending(int limit) {
        List<StoredEvent> events = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT id, event_type, payload, attempts FROM pending_events ORDER BY id LIMIT ?")) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Class<? extends QuestionEvent> type = TYPES.get(rs.getString("event_type"));
                    if (type == null) {
                        throw new IllegalStateException("Tipo de evento pendiente desconocido: " + rs.getString("event_type"));
                    }
                    events.add(new StoredEvent(rs.getLong("id"),
                            mapper.readValue(rs.getString("payload"), type), rs.getInt("attempts")));
                }
            }
        } catch (SQLException | JsonProcessingException e) {
            throw new RuntimeException("No se pudo leer la cola de eventos pendientes", e);
        }
        return events;
    }

    @Override
    public synchronized void markDelivered(long id) {
        try (PreparedStatement ps = connection.prepareStatement("DELETE FROM pending_events WHERE id = ?")) {
            ps.setLong(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo retirar de la cola el evento pendiente " + id, e);
        }
    }

    @Override
    public synchronized void recordFailure(long id, String reason) {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE pending_events SET attempts = attempts + 1, last_error = ? WHERE id = ?")) {
            ps.setString(1, reason);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("No se pudo registrar el fallo del evento pendiente " + id, e);
        }
    }

    private static String typeNameOf(QuestionEvent event) {
        for (Map.Entry<String, Class<? extends QuestionEvent>> type : TYPES.entrySet()) {
            if (type.getValue().isInstance(event)) {
                return type.getKey();
            }
        }
        throw new IllegalArgumentException("Tipo de evento no soportado por la cola: " + event.getClass().getName());
    }
}

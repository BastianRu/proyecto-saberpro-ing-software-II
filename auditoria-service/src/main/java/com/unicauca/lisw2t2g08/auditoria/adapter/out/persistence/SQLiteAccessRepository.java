package com.unicauca.lisw2t2g08.auditoria.adapter.out.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import com.unicauca.lisw2t2g08.auditoria.application.port.out.IAccessRepository;
import com.unicauca.lisw2t2g08.auditoria.domain.AccessRecord;

/**
 * Implementación JDBC de IAccessRepository. Igual que el repositorio de preguntas, la idempotencia
 * la garantiza la restricción UNIQUE de event_id con INSERT OR IGNORE.
 */
public class SQLiteAccessRepository implements IAccessRepository {

    private final Connection connection;

    public SQLiteAccessRepository(Connection connection) {
        this.connection = connection;
    }

    @Override
    public synchronized boolean saveIfNew(AccessRecord record) {
        String sql = "INSERT OR IGNORE INTO access_records (event_id, username, successful, reason, occurred_at)"
                + " VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, record.eventId());
            ps.setString(2, record.username());
            ps.setInt(3, record.successful() ? 1 : 0);
            ps.setString(4, record.reason());
            ps.setString(5, record.occurredAt().toString());
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException("Error al guardar el registro de acceso " + record.eventId(), e);
        }
    }

    @Override
    public synchronized List<AccessRecord> findByUsername(String username) {
        String sql = "SELECT * FROM access_records WHERE username = ? ORDER BY occurred_at, id";
        List<AccessRecord> records = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    records.add(new AccessRecord(rs.getString("event_id"), rs.getString("username"),
                            rs.getInt("successful") == 1, rs.getString("reason"),
                            Instant.parse(rs.getString("occurred_at"))));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Error al consultar los accesos de " + username, e);
        }
        return records;
    }
}

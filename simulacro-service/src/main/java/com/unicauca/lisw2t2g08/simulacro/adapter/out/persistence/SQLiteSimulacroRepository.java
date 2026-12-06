package com.unicauca.lisw2t2g08.simulacro.adapter.out.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/**
 * Adaptador de salida: implementa ISimulacroRepository con JDBC sobre SQLite. Las preguntas se
 * guardan completas (copia, no referencia al Banco). Los métodos son synchronized porque los hilos
 * HTTP comparten una sola conexión.
 */
public class SQLiteSimulacroRepository implements ISimulacroRepository {

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() { };

    private final Connection connection;
    private final ObjectMapper json = new ObjectMapper();

    public SQLiteSimulacroRepository(Connection connection) {
        this.connection = connection;
    }

    @Override
    public synchronized void save(Simulacro simulacro) {
        try {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                insertSimulacro(simulacro);
                insertQuestions(simulacro);
                connection.commit();
            } catch (SQLException | JsonProcessingException e) {
                connection.rollback(); // o se guarda el simulacro entero o nada
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException | JsonProcessingException e) {
            throw new IllegalStateException("Error al guardar el simulacro " + simulacro.id(), e);
        }
    }

    private void insertSimulacro(Simulacro s) throws SQLException {
        String sql = "INSERT INTO simulacros (id, student_login, competence, topic, difficulty,"
                + " time_limit_seconds, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, s.id());
            ps.setString(2, s.studentLogin());
            ps.setString(3, s.filter().competence());
            ps.setString(4, s.filter().topic());
            ps.setString(5, s.filter().difficulty() == null ? null : s.filter().difficulty().name());
            ps.setLong(6, s.timeLimit().toSeconds());
            ps.setString(7, s.createdAt().toString());
            ps.executeUpdate();
        }
    }

    private void insertQuestions(Simulacro s) throws SQLException, JsonProcessingException {
        String sql = "INSERT INTO simulacro_questions (simulacro_id, position, question_id, name, context,"
                + " statement, options, correct_index, competence, topic, difficulty)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            int position = 0;
            for (ExamQuestion q : s.questions()) {
                ps.setString(1, s.id());
                ps.setInt(2, position++);
                ps.setString(3, q.id());
                ps.setString(4, q.name());
                ps.setString(5, q.context());
                ps.setString(6, q.statement());
                ps.setString(7, json.writeValueAsString(q.options()));
                ps.setInt(8, q.correctIndex());
                ps.setString(9, q.competence());
                ps.setString(10, q.topic());
                ps.setString(11, q.difficulty() == null ? null : q.difficulty().name());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public synchronized Optional<Simulacro> findById(String id) {
        try (PreparedStatement ps = connection.prepareStatement("SELECT * FROM simulacros WHERE id = ?")) {
            ps.setString(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                SimulacroFilter filter = new SimulacroFilter(rs.getString("competence"), rs.getString("topic"),
                        difficulty(rs.getString("difficulty")));
                return Optional.of(new Simulacro(id, rs.getString("student_login"), filter, questionsOf(id),
                        Duration.ofSeconds(rs.getLong("time_limit_seconds")),
                        Instant.parse(rs.getString("created_at"))));
            }
        } catch (SQLException | JsonProcessingException e) {
            throw new IllegalStateException("Error al consultar el simulacro " + id, e);
        }
    }

    private List<ExamQuestion> questionsOf(String simulacroId) throws SQLException, JsonProcessingException {
        List<ExamQuestion> questions = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM simulacro_questions WHERE simulacro_id = ? ORDER BY position")) {
            ps.setString(1, simulacroId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    questions.add(new ExamQuestion(rs.getString("question_id"), rs.getString("name"),
                            rs.getString("context"), rs.getString("statement"),
                            json.readValue(rs.getString("options"), STRING_LIST), rs.getInt("correct_index"),
                            rs.getString("competence"), rs.getString("topic"),
                            difficulty(rs.getString("difficulty"))));
                }
            }
        }
        return questions;
    }

    private static DifficultyLevel difficulty(String value) {
        return value == null ? null : DifficultyLevel.valueOf(value);
    }
}

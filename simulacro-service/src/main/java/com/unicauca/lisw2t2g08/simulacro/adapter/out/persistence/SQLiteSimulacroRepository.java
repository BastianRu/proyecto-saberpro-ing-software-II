package com.unicauca.lisw2t2g08.simulacro.adapter.out.persistence;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroStatus;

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
                + " time_limit_seconds, created_at, status, submitted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, s.id());
            ps.setString(2, s.studentLogin());
            ps.setString(3, s.filter().competence());
            ps.setString(4, s.filter().topic());
            ps.setString(5, s.filter().difficulty() == null ? null : s.filter().difficulty().name());
            ps.setLong(6, s.timeLimit().toSeconds());
            ps.setString(7, s.createdAt().toString());
            ps.setString(8, s.status().name());
            ps.setString(9, s.submittedAt() == null ? null : s.submittedAt().toString());
            ps.executeUpdate();
        }
    }

    private void insertQuestions(Simulacro s) throws SQLException, JsonProcessingException {
        String sql = "INSERT INTO simulacro_questions (simulacro_id, position, question_id, name, context,"
                + " statement, options, correct_index, competence, topic, difficulty, selected_index)"
                + " VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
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
                setNullableInt(ps, 12, s.answers().get(q.id()));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    @Override
    public synchronized void update(Simulacro s) {
        try {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE simulacros SET status = ?, submitted_at = ? WHERE id = ?")) {
                    ps.setString(1, s.status().name());
                    ps.setString(2, s.submittedAt() == null ? null : s.submittedAt().toString());
                    ps.setString(3, s.id());
                    if (ps.executeUpdate() == 0) {
                        throw new SQLException("No existe el simulacro " + s.id());
                    }
                }
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE simulacro_questions SET selected_index = ? WHERE simulacro_id = ? AND question_id = ?")) {
                    for (ExamQuestion q : s.questions()) {
                        setNullableInt(ps, 1, s.answers().get(q.id()));
                        ps.setString(2, s.id());
                        ps.setString(3, q.id());
                        ps.addBatch();
                    }
                    ps.executeBatch();
                }
                connection.commit();
            } catch (SQLException e) {
                connection.rollback(); // o se guarda todo el cambio o nada
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Error al actualizar el simulacro " + s.id(), e);
        }
    }

    @Override
    public synchronized List<Simulacro> findByStudent(String studentLogin) {
        List<Simulacro> found = loadAll("SELECT id FROM simulacros WHERE student_login = ?", studentLogin);
        found.sort(Comparator.comparing(Simulacro::createdAt).reversed());
        return found;
    }

    @Override
    public synchronized List<Simulacro> findAll() {
        List<Simulacro> found = loadAll("SELECT id FROM simulacros");
        found.sort(Comparator.comparing(Simulacro::createdAt));
        return found;
    }

    // Lee los ids y luego carga cada simulacro con findById. Son varias consultas por simulacro,
    // aceptable con SQLite local; el orden se aplica en Java porque created_at es texto ISO-8601
    // y las fracciones de segundo distintas no ordenan bien como cadena.
    private List<Simulacro> loadAll(String idsSql, String... parameters) {
        List<String> ids = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(idsSql)) {
            for (int i = 0; i < parameters.length; i++) {
                ps.setString(i + 1, parameters[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getString("id"));
                }
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Error al listar simulacros", e);
        }
        List<Simulacro> simulacros = new ArrayList<>();
        for (String id : ids) {
            findById(id).ifPresent(simulacros::add);
        }
        return simulacros;
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, java.sql.Types.INTEGER);
        } else {
            ps.setInt(index, value);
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
                Map<String, Integer> answers = new LinkedHashMap<>();
                List<ExamQuestion> questions = questionsOf(id, answers);
                String submitted = rs.getString("submitted_at");
                return Optional.of(Simulacro.reconstitute(id, rs.getString("student_login"), filter, questions,
                        Duration.ofSeconds(rs.getLong("time_limit_seconds")),
                        Instant.parse(rs.getString("created_at")), SimulacroStatus.valueOf(rs.getString("status")),
                        answers, submitted == null ? null : Instant.parse(submitted)));
            }
        } catch (SQLException | JsonProcessingException e) {
            throw new IllegalStateException("Error al consultar el simulacro " + id, e);
        }
    }

    // Lee las preguntas en orden y deja en 'answers' la opción marcada de cada una respondida
    private List<ExamQuestion> questionsOf(String simulacroId, Map<String, Integer> answers)
            throws SQLException, JsonProcessingException {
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
                    int selected = rs.getInt("selected_index");
                    if (!rs.wasNull()) {
                        answers.put(rs.getString("question_id"), selected);
                    }
                }
            }
        }
        return questions;
    }

    private static DifficultyLevel difficulty(String value) {
        return value == null ? null : DifficultyLevel.valueOf(value);
    }
}

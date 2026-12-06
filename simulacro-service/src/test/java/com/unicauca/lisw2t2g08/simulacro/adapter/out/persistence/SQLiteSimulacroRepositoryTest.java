package com.unicauca.lisw2t2g08.simulacro.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.simulacro.config.SimulacroConfig;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.Questions;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroBuilder;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/** Persistencia contra SQLite en memoria, con el mismo esquema que crea la configuración. */
class SQLiteSimulacroRepositoryTest {

    private Connection connection;
    private SQLiteSimulacroRepository repository;

    @BeforeEach
    void setUp() throws SQLException {
        connection = new SimulacroConfig().connection("jdbc:sqlite::memory:");
        repository = new SQLiteSimulacroRepository(connection);
    }

    @AfterEach
    void tearDown() throws SQLException {
        connection.close();
    }

    private static Simulacro simulacro(SimulacroFilter filter, List<ExamQuestion> pool, int quantity) {
        return new SimulacroBuilder(new Random(3)).forStudent("ana").withFilter(filter).withQuantity(quantity)
                .withTimeLimit(Duration.ofMinutes(90)).createdAt(Instant.parse("2026-12-06T10:00:00Z")).build(pool);
    }

    @Test
    void guardaYRecuperaElSimulacroCompleto() {
        Simulacro saved = simulacro(new SimulacroFilter("Lectura", "T1", DifficultyLevel.MEDIA),
                Questions.many(8, "Lectura", "T1", DifficultyLevel.MEDIA), 5);

        repository.save(saved);
        Simulacro loaded = repository.findById(saved.id()).orElseThrow();

        assertEquals(saved, loaded);
    }

    @Test
    void conservaElOrdenDeLasPreguntasYLasOpciones() {
        Simulacro saved = simulacro(SimulacroFilter.none(),
                Questions.many(12, "Lectura", "T1", DifficultyLevel.ALTA), 12);

        repository.save(saved);
        Simulacro loaded = repository.findById(saved.id()).orElseThrow();

        assertEquals(saved.questions().stream().map(ExamQuestion::id).toList(),
                loaded.questions().stream().map(ExamQuestion::id).toList());
        assertEquals(saved.questions().get(0).options(), loaded.questions().get(0).options());
        assertEquals(2, loaded.questions().get(0).correctIndex());
    }

    @Test
    void unFiltroVacioYUnaDificultadNulaSobrevivenAlViaje() {
        ExamQuestion sinNivel = Questions.question("P-001", "Lectura", "T1", null);

        Simulacro saved = simulacro(SimulacroFilter.none(), List.of(sinNivel), 1);
        repository.save(saved);

        Simulacro loaded = repository.findById(saved.id()).orElseThrow();
        assertTrue(loaded.filter().isEmpty());
        assertEquals(null, loaded.questions().get(0).difficulty());
    }

    @Test
    void unIdInexistenteDevuelveVacio() {
        assertTrue(repository.findById("no-existe").isEmpty());
    }

    @Test
    void siFallaAlGuardarLasPreguntasNoQuedaElSimulacroSuelto() throws SQLException {
        Simulacro saved = simulacro(SimulacroFilter.none(), Questions.many(3, "L", "T", DifficultyLevel.BAJA), 3);
        try (Statement st = connection.createStatement()) {
            st.execute("DROP TABLE simulacro_questions"); // fuerza el fallo en el segundo INSERT
        }

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> repository.save(saved));

        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM simulacros")) {
            rs.next();
            assertEquals(0, rs.getInt(1), "la transacción debe revertir el simulacro");
        }
    }
}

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
import java.util.Map;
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
import com.unicauca.lisw2t2g08.simulacro.domain.Score;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroStatus;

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

        // equals compara solo el id; aquí se comprueba además cada dato
        assertEquals(saved, loaded);
        assertEquals(saved.studentLogin(), loaded.studentLogin());
        assertEquals(saved.filter(), loaded.filter());
        assertEquals(saved.questions(), loaded.questions());
        assertEquals(saved.timeLimit(), loaded.timeLimit());
        assertEquals(saved.createdAt(), loaded.createdAt());
        assertEquals(SimulacroStatus.EN_CURSO, loaded.status());
        assertTrue(loaded.answers().isEmpty());
    }

    @Test
    void updateGuardaLasRespuestasSinTocarLasPreguntas() {
        Simulacro s = simulacro(SimulacroFilter.none(), Questions.many(4, "Lectura", "T1", DifficultyLevel.MEDIA), 4);
        repository.save(s);
        String p1 = s.questions().get(0).id();
        String p2 = s.questions().get(1).id();

        s.answer(p1, 3, s.createdAt().plusSeconds(10));
        s.answer(p2, 0, s.createdAt().plusSeconds(20));
        repository.update(s);
        s.answer(p1, 2, s.createdAt().plusSeconds(30)); // reemplaza la anterior
        repository.update(s);

        Simulacro loaded = repository.findById(s.id()).orElseThrow();
        assertEquals(Map.of(p1, 2, p2, 0), loaded.answers());
        assertEquals(s.questions(), loaded.questions());
        assertEquals(SimulacroStatus.EN_CURSO, loaded.status());
    }

    @Test
    void unSimulacroCalificadoVuelveCalificadoConSuPuntajeYSuFecha() {
        Simulacro s = simulacro(SimulacroFilter.none(), Questions.many(4, "Lectura", "T1", DifficultyLevel.MEDIA), 4);
        repository.save(s);
        s.answer(s.questions().get(0).id(), 2, s.createdAt().plusSeconds(5)); // la correcta es la 2
        s.answer(s.questions().get(1).id(), 1, s.createdAt().plusSeconds(6));
        s.submit(s.createdAt().plusSeconds(60));
        repository.update(s);

        Simulacro loaded = repository.findById(s.id()).orElseThrow();

        assertEquals(SimulacroStatus.CALIFICADO, loaded.status());
        assertEquals(new Score(1, 4), loaded.score().orElseThrow());
        assertEquals(s.createdAt().plusSeconds(60), loaded.submittedAt());
        assertEquals(s.results(), loaded.results());
    }

    @Test
    void laCalificacionPorVencimientoSobreviveAlViaje() {
        Simulacro s = simulacro(SimulacroFilter.none(), Questions.many(2, "Lectura", "T1", DifficultyLevel.MEDIA), 2);
        repository.save(s);
        s.closeIfExpired(s.deadline().plusSeconds(1));
        repository.update(s);

        Simulacro loaded = repository.findById(s.id()).orElseThrow();

        assertEquals(s.deadline(), loaded.submittedAt());
    }

    @Test
    void actualizarUnSimulacroQueNoExisteFalla() {
        Simulacro s = simulacro(SimulacroFilter.none(), Questions.many(2, "L", "T", DifficultyLevel.BAJA), 2);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> repository.update(s));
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

    private Simulacro saveFor(String student, Instant createdAt) {
        Simulacro s = new SimulacroBuilder(new Random(3)).forStudent(student).withQuantity(2)
                .withTimeLimit(Duration.ofMinutes(60)).createdAt(createdAt)
                .build(Questions.many(4, "Lectura", "T1", DifficultyLevel.MEDIA));
        repository.save(s);
        return s;
    }

    @Test
    void findByStudentDevuelveSoloLosDelEstudianteDelMasRecienteAlMasAntiguo() {
        Simulacro old = saveFor("ana", Instant.parse("2026-12-01T10:00:00Z"));
        Simulacro recent = saveFor("ana", Instant.parse("2026-12-03T10:00:00Z"));
        saveFor("beto", Instant.parse("2026-12-02T10:00:00Z"));

        List<Simulacro> found = repository.findByStudent("ana");

        assertEquals(List.of(recent.id(), old.id()), found.stream().map(Simulacro::id).toList());
        assertTrue(repository.findByStudent("nadie").isEmpty());
    }

    @Test
    void elOrdenPorFechaNoDependeDeLaFormaDeEscribirLasFracciones() {
        // Como texto, "…:00.500Z" queda antes que "…:00Z"; el orden debe ser el del instante
        Simulacro exact = saveFor("ana", Instant.parse("2026-12-01T10:00:00Z"));
        Simulacro half = saveFor("ana", Instant.parse("2026-12-01T10:00:00.500Z"));

        assertEquals(List.of(half.id(), exact.id()),
                repository.findByStudent("ana").stream().map(Simulacro::id).toList());
    }

    @Test
    void findAllDevuelveLosDeTodosDelMasAntiguoAlMasReciente() {
        Simulacro b = saveFor("beto", Instant.parse("2026-12-02T10:00:00Z"));
        Simulacro a = saveFor("ana", Instant.parse("2026-12-01T10:00:00Z"));

        assertEquals(List.of(a.id(), b.id()), repository.findAll().stream().map(Simulacro::id).toList());
    }

    @Test
    void losSimulacrosListadosTraenSusRespuestasYSuCalificacion() {
        Simulacro s = saveFor("ana", Instant.parse("2026-12-01T10:00:00Z"));
        s.answer(s.questions().get(0).id(), 2, s.createdAt().plusSeconds(5));
        s.submit(s.createdAt().plusSeconds(30));
        repository.update(s);

        Simulacro listed = repository.findByStudent("ana").get(0);

        assertEquals(SimulacroStatus.CALIFICADO, listed.status());
        assertEquals(s.score(), listed.score());
        assertEquals(s.answers(), listed.answers());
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

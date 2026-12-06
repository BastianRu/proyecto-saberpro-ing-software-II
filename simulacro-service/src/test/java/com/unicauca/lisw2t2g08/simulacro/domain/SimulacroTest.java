package com.unicauca.lisw2t2g08.simulacro.domain;

import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.many;
import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.question;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Invariantes del agregado y de la pregunta copiada. */
class SimulacroTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private final List<ExamQuestion> questions = many(3, "Lectura", "T1", DifficultyLevel.MEDIA);

    private Simulacro simulacro(String id, String student, List<ExamQuestion> qs, Duration limit, Instant at) {
        return new Simulacro(id, student, null, qs, limit, at);
    }

    @Test
    void conDatosValidosSeCreaYElFiltroNuloEsSinFiltro() {
        Simulacro s = simulacro("s-1", "ana", questions, Duration.ofMinutes(30), NOW);

        assertTrue(s.filter().isEmpty());
    }

    @Test
    void rechazaDatosObligatoriosFaltantes() {
        assertThrows(IllegalArgumentException.class, () -> simulacro(" ", "ana", questions, Duration.ofMinutes(1), NOW));
        assertThrows(IllegalArgumentException.class, () -> simulacro("s", null, questions, Duration.ofMinutes(1), NOW));
        assertThrows(IllegalArgumentException.class, () -> simulacro("s", "ana", List.of(), Duration.ofMinutes(1), NOW));
        assertThrows(IllegalArgumentException.class, () -> simulacro("s", "ana", questions, Duration.ZERO, NOW));
        assertThrows(IllegalArgumentException.class, () -> simulacro("s", "ana", questions, Duration.ofMinutes(1), null));
    }

    @Test
    void rechazaPreguntasRepetidas() {
        List<ExamQuestion> repetidas = List.of(questions.get(0), questions.get(0));

        assertThrows(IllegalArgumentException.class,
                () -> simulacro("s", "ana", repetidas, Duration.ofMinutes(1), NOW));
    }

    @Test
    void laListaDePreguntasEsInmutable() {
        Simulacro s = simulacro("s", "ana", new ArrayList<>(questions), Duration.ofMinutes(1), NOW);

        assertThrows(UnsupportedOperationException.class, () -> s.questions().add(question("P-9", "L", "T", null)));
    }

    @Test
    void laPreguntaExigeEnunciadoYOpcionCorrectaExistente() {
        List<String> options = List.of("A", "B");

        assertThrows(IllegalArgumentException.class,
                () -> new ExamQuestion("P-1", "n", "c", " ", options, 0, "L", "T", null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExamQuestion("P-1", "n", "c", "¿Qué?", List.of("solo una"), 0, "L", "T", null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExamQuestion("P-1", "n", "c", "¿Qué?", options, 2, "L", "T", null));
        assertThrows(IllegalArgumentException.class,
                () -> new ExamQuestion(null, "n", "c", "¿Qué?", options, 0, "L", "T", null));
    }
}

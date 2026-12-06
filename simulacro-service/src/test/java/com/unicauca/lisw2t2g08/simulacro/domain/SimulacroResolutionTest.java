package com.unicauca.lisw2t2g08.simulacro.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** HU06.2: respuestas, tiempo máximo, calificación automática y cierre del simulacro. */
class SimulacroResolutionTest {

    private static final Instant START = Instant.parse("2026-12-06T10:00:00Z");
    private static final Duration LIMIT = Duration.ofMinutes(60);
    private static final Instant DEADLINE = START.plus(LIMIT);

    // Cuatro preguntas P-001..P-004; la opción correcta de todas es la 2
    private static Simulacro fresh() {
        return new Simulacro("s-1", "ana", null, Questions.many(4, "Lectura", "T1", DifficultyLevel.MEDIA), LIMIT, START);
    }

    private static Instant at(long minutes) {
        return START.plus(Duration.ofMinutes(minutes));
    }

    // ---- tiempo

    @Test
    void elVencimientoEsLaGeneracionMasElTiempoMaximo() {
        assertEquals(DEADLINE, fresh().deadline());
    }

    @Test
    void elTiempoRestanteDisminuyeYNuncaEsNegativo() {
        Simulacro s = fresh();

        assertEquals(Duration.ofMinutes(60), s.remaining(START));
        assertEquals(Duration.ofMinutes(45), s.remaining(at(15)));
        assertEquals(Duration.ZERO, s.remaining(DEADLINE));
        assertEquals(Duration.ZERO, s.remaining(at(500)));
    }

    @Test
    void justoEnElVencimientoYaSeAgotoElTiempo() {
        Simulacro s = fresh();

        assertFalse(s.isExpiredAt(DEADLINE.minusSeconds(1)));
        assertTrue(s.isExpiredAt(DEADLINE));
    }

    // ---- responder

    @Test
    void recienGeneradoEstaEnCursoYSinRespuestas() {
        Simulacro s = fresh();

        assertEquals(SimulacroStatus.EN_CURSO, s.status());
        assertTrue(s.answers().isEmpty());
        assertTrue(s.score().isEmpty());
        assertTrue(s.results().isEmpty());
        assertNull(s.submittedAt());
    }

    @Test
    void registraUnaRespuestaYLaReemplazaAlResponderDeNuevo() {
        Simulacro s = fresh();

        s.answer("P-001", 0, at(1));
        s.answer("P-001", 3, at(2));

        assertEquals(Map.of("P-001", 3), s.answers());
    }

    @Test
    void rechazaUnaPreguntaQueNoEsDelSimulacro() {
        assertThrows(IllegalArgumentException.class, () -> fresh().answer("P-999", 0, at(1)));
    }

    @Test
    void rechazaUnaOpcionInexistenteONula() {
        Simulacro s = fresh();

        assertThrows(IllegalArgumentException.class, () -> s.answer("P-001", -1, at(1)));
        assertThrows(IllegalArgumentException.class, () -> s.answer("P-001", 5, at(1))); // hay 5: índices 0 a 4
        assertThrows(IllegalArgumentException.class, () -> s.answer("P-001", null, at(1)));
        assertTrue(s.answers().isEmpty(), "una respuesta inválida no deja rastro");
    }

    @Test
    void noSeRespondeDespuesDelVencimiento() {
        Simulacro s = fresh();

        assertThrows(SimulacroClosedException.class, () -> s.answer("P-001", 2, DEADLINE));
        assertTrue(s.answers().isEmpty());
    }

    // ---- calificar

    @Test
    void calificaCuantasAcerto() {
        Simulacro s = fresh();
        s.answer("P-001", 2, at(1)); // acierta
        s.answer("P-002", 2, at(2)); // acierta
        s.answer("P-003", 0, at(3)); // falla

        Score score = s.submit(at(10));

        assertEquals(new Score(2, 4), score);
        assertEquals(50.0, score.percentage());
        assertEquals(SimulacroStatus.CALIFICADO, s.status());
        assertEquals(at(10), s.submittedAt());
    }

    @Test
    void laPreguntaSinResponderCuentaComoIncorrecta() {
        Simulacro s = fresh();
        s.answer("P-001", 2, at(1));

        s.submit(at(5));

        List<QuestionResult> results = s.results();
        assertEquals(new Score(1, 4), s.score().orElseThrow());
        assertTrue(results.get(0).correct());
        assertNull(results.get(3).selectedOption());
        assertFalse(results.get(3).correct());
    }

    @Test
    void sinResponderNadaElPuntajeEsCero() {
        Simulacro s = fresh();

        assertEquals(new Score(0, 4), s.submit(at(1)));
    }

    @Test
    void elResultadoIndicaLaOpcionMarcadaYLaCorrecta() {
        Simulacro s = fresh();
        s.answer("P-002", 4, at(1));
        s.submit(at(2));

        QuestionResult r = s.results().get(1);
        assertEquals("P-002", r.questionId());
        assertEquals(4, r.selectedOption());
        assertEquals(2, r.correctOption());
        assertFalse(r.correct());
    }

    @Test
    void elPorcentajeSeRedondeaAUnDecimal() {
        assertEquals(33.3, new Score(1, 3).percentage());
        assertEquals(66.7, new Score(2, 3).percentage());
        assertEquals(100.0, new Score(3, 3).percentage());
    }

    @Test
    void unPuntajeInvalidoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new Score(5, 4));
        assertThrows(IllegalArgumentException.class, () -> new Score(-1, 4));
        assertThrows(IllegalArgumentException.class, () -> new Score(0, 0));
    }

    // ---- cierre

    @Test
    void calificadoNoSePuedeModificar() {
        Simulacro s = fresh();
        s.submit(at(5));

        assertThrows(SimulacroClosedException.class, () -> s.answer("P-001", 2, at(6)));
        assertThrows(SimulacroClosedException.class, () -> s.submit(at(7)));
        assertEquals(at(5), s.submittedAt(), "la fecha de calificación no cambia");
    }

    @Test
    void noSePuedeEnviarDespuesDelVencimiento() {
        assertThrows(SimulacroClosedException.class, () -> fresh().submit(DEADLINE));
    }

    // ---- calificación automática al agotarse el tiempo

    @Test
    void siSeAgotaElTiempoSeCalificaConLoQueSeHabiaRespondido() {
        Simulacro s = fresh();
        s.answer("P-001", 2, at(10));
        s.answer("P-002", 2, at(20));

        boolean closed = s.closeIfExpired(DEADLINE.plusSeconds(1));

        assertTrue(closed);
        assertEquals(new Score(2, 4), s.score().orElseThrow());
    }

    @Test
    void laCalificacionPorVencimientoQuedaConLaHoraDelVencimiento() {
        Simulacro s = fresh();

        s.closeIfExpired(at(500)); // se detecta mucho después

        assertEquals(DEADLINE, s.submittedAt());
    }

    @Test
    void antesDelVencimientoNoSeCalificaSola() {
        Simulacro s = fresh();

        assertFalse(s.closeIfExpired(DEADLINE.minusSeconds(1)));
        assertEquals(SimulacroStatus.EN_CURSO, s.status());
    }

    @Test
    void unSimulacroYaCalificadoNoSeVuelveACalificar() {
        Simulacro s = fresh();
        s.submit(at(5));

        assertFalse(s.closeIfExpired(at(500)));
        assertEquals(at(5), s.submittedAt());
    }

    @Test
    void unCalificadoNoTieneTiempoRestante() {
        Simulacro s = fresh();
        s.submit(at(5));

        assertEquals(Duration.ZERO, s.remaining(at(6)));
    }

    // ---- reconstrucción desde lo guardado

    @Test
    void reconstruyeUnSimulacroCalificadoConSusRespuestas() {
        Simulacro s = Simulacro.reconstitute("s-1", "ana", null, Questions.many(4, "Lectura", "T1", DifficultyLevel.MEDIA),
                LIMIT, START, SimulacroStatus.CALIFICADO, Map.of("P-001", 2, "P-002", 0), at(9));

        assertEquals(new Score(1, 4), s.score().orElseThrow());
        assertEquals(at(9), s.submittedAt());
    }

    @Test
    void noReconstruyeUnCalificadoSinFechaNiRespuestasAjenas() {
        List<ExamQuestion> qs = Questions.many(2, "L", "T", DifficultyLevel.BAJA);

        assertThrows(IllegalArgumentException.class, () -> Simulacro.reconstitute("s", "ana", null, qs, LIMIT, START,
                SimulacroStatus.CALIFICADO, Map.of(), null));
        assertThrows(IllegalArgumentException.class, () -> Simulacro.reconstitute("s", "ana", null, qs, LIMIT, START,
                SimulacroStatus.EN_CURSO, Map.of("P-999", 1), null));
    }

    @Test
    void dosSimulacrosConElMismoIdSonIguales() {
        assertEquals(fresh(), fresh());
        assertEquals(fresh().hashCode(), fresh().hashCode());
    }
}

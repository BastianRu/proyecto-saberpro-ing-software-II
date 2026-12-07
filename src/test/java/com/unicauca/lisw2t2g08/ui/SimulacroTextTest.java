package com.unicauca.lisw2t2g08.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.domain.Performance;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroStatus;

/** Textos de las ventanas de simulacros y de desempeño: no necesitan el toolkit gráfico. */
class SimulacroTextTest {

    private static Simulacro.Question question(String id, String statement, Integer selected, Boolean correct, Integer right) {
        return new Simulacro.Question(id, id, "ctx", statement, List.of("Uno", "Dos", "Tres"), null, null, null,
                selected, correct, right);
    }

    private static Simulacro graded() {
        return new Simulacro("S-1", "ana", SimulacroStatus.CALIFICADO, Instant.parse("2026-12-06T10:00:00Z"),
                Instant.parse("2026-12-06T11:00:00Z"), 3600, 0, 3, new Simulacro.Filter(null, null, null),
                List.of(question("P-1", "¿Primera?", 0, true, 0),
                        question("P-2", "¿Segunda?", 2, false, 1),
                        question("P-3", "¿Tercera?", null, false, 0)),
                new Simulacro.Score(1, 3, 33.333), Instant.parse("2026-12-06T10:30:00Z"));
    }

    @Test
    void lasOpcionesLlevanSuLetra() {
        assertEquals("A. Uno", SimulacroText.option(0, "Uno"));
        assertEquals("C. Tres", SimulacroText.option(2, "Tres"));
    }

    @Test
    void elPuntajeSeMuestraConLaComaDecimal() {
        assertEquals("1 de 3 (33,3 %)", SimulacroText.score(new Simulacro.Score(1, 3, 33.333)));
        assertEquals("-", SimulacroText.score(null));
    }

    @Test
    void cuentaLasPreguntasRespondidas() {
        assertEquals(2, SimulacroText.answered(graded()));
    }

    @Test
    void elDetalleDiceQueMarcoYCualEraLaCorrectaSoloDondeFallo() {
        String text = SimulacroText.results(graded());

        assertTrue(text.contains("Puntaje: 1 de 3 (33,3 %)"));
        assertTrue(text.contains("1. [Acertó] ¿Primera?"));
        assertTrue(text.contains("2. [Falló] ¿Segunda?"));
        assertTrue(text.contains("Tu respuesta: C. Tres"));
        assertTrue(text.contains("Respuesta correcta: B. Dos"));
        assertFalse(text.substring(0, text.indexOf("2. [Falló]")).contains("Respuesta correcta"),
                "una pregunta acertada no repite la respuesta correcta");
    }

    @Test
    void laPreguntaSinResponderCuentaComoIncorrectaYAsiSeMuestra() {
        String text = SimulacroText.results(graded());

        assertTrue(text.contains("3. [Sin responder] ¿Tercera?"));
        assertTrue(text.contains("Tu respuesta: -"));
    }

    // ---- desempeño por grupos

    @Test
    void elTitularNombraAlMejorYAlPeor() {
        Performance.Group best = new Performance.Group("Ciudadanas", 2, 2, 2, true, 100.0);
        Performance.Group worst = new Performance.Group("Lectura", 3, 3, 2, true, 66.6);

        String headline = GroupedPane.headlineOf(new Performance.Grouped("competencia", 2, List.of(best, worst), best, worst));

        assertEquals("Mejor resultado: Ciudadanas (100,0 %)   |   Peor resultado: Lectura (66,6 %)", headline);
    }

    @Test
    void sinConQueContrastarElTitularExplicaElMinimo() {
        Performance.Group lone = new Performance.Group("Lectura", 1, 1, 1, false, null);

        assertTrue(GroupedPane.headlineOf(new Performance.Grouped("competencia", 5, List.of(lone), null, null))
                .contains("al menos 5 preguntas respondidas"));
    }

    @Test
    void sinGruposDiceQueNoHayDatos() {
        assertEquals("Sin datos todavía.",
                GroupedPane.headlineOf(new Performance.Grouped("competencia", 5, List.of(), null, null)));
    }

    @Test
    void relojYPorcentajeNuncaSonNegativosNiNulos() {
        assertEquals("01:05", Fx.clock(65));
        assertEquals("00:00", Fx.clock(-3));
        assertEquals("-", Fx.percent(null));
    }
}

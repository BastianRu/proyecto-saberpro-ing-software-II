package com.unicauca.lisw2t2g08.simulacro.domain;

import static com.unicauca.lisw2t2g08.simulacro.domain.GradedSimulacros.graded;
import static com.unicauca.lisw2t2g08.simulacro.domain.GradedSimulacros.inProgress;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Reglas de cálculo del desempeño (HU07.1, HU07.2 y HU07.3), sin framework ni base de datos. */
class PerformanceTest {

    private static final Instant DAY1 = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant DAY2 = Instant.parse("2026-12-02T10:00:00Z");
    private static final Instant DAY3 = Instant.parse("2026-12-03T10:00:00Z");

    private static CompetencePerformance competence(Performance p, String name) {
        return p.competences().stream().filter(c -> c.competence().equals(name)).findFirst().orElseThrow();
    }

    // ---- HU07.1: cantidad, promedio y evolución

    @Test
    void sinSimulacrosElDesempenoEstaVacio() {
        Performance p = Performance.of(List.of(), 1);

        assertEquals(0, p.simulacros());
        assertNull(p.average());
        assertTrue(p.evolution().isEmpty());
        assertTrue(p.competences().isEmpty());
        assertNull(p.strongest());
        assertNull(p.weakest());
    }

    @Test
    void unSimulacroEnCursoNoCuentaTodaviaNoTieneResultado() {
        Performance p = Performance.of(List.of(
                inProgress("s1", "ana", DAY1, "Lectura:2", "Lectura:2"),
                graded("s2", "ana", DAY2, "Lectura:2", "Lectura:0")), 1);

        assertEquals(1, p.simulacros());
        assertEquals(50.0, p.average());
        assertEquals(1, p.evolution().size());
    }

    @Test
    void elPromedioEsElDeLosPorcentajesNoElDeLasPreguntasJuntas() {
        // s1: 3 de 4 = 75 %; s2: 1 de 2 = 50 %. Promedio de porcentajes = 62,5; juntas serían 4/6 = 66,7
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "L:2", "L:2", "L:2", "L:0"),
                graded("s2", "ana", DAY2, "L:2", "L:0")), 1);

        assertEquals(2, p.simulacros());
        assertEquals(62.5, p.average());
    }

    @Test
    void elPromedioSeRedondeaUnaSolaVezAlFinal() {
        // 0/2 = 0 % y 2/3 = 66,666... %: la media exacta es 33,33... -> 33,3.
        // Si cada porcentaje se redondeara antes (0 y 66,7), la media sería 33,35 y saldría 33,4
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "L:0", "L:0"),
                graded("s2", "ana", DAY2, "L:2", "L:2", "L:0")), 1);

        assertEquals(33.3, p.average());
    }

    @Test
    void laEvolucionVaEnOrdenCronologicoDeCalificacionSeaCualSeaElOrdenDeEntrada() {
        Performance p = Performance.of(List.of(
                graded("tarde", "ana", DAY3, "L:2", "L:2"),
                graded("primero", "ana", DAY1, "L:0", "L:0"),
                graded("medio", "ana", DAY2, "L:2", "L:0")), 1);

        assertEquals(List.of("primero", "medio", "tarde"),
                p.evolution().stream().map(ProgressPoint::simulacroId).toList());
        assertEquals(List.of(0.0, 50.0, 100.0), p.evolution().stream().map(ProgressPoint::percentage).toList());
        assertEquals(DAY1.plusSeconds(60), p.evolution().get(0).submittedAt());
    }

    @Test
    void unSimulacroCalificadoPorVencimientoCuentaConLaHoraDelVencimiento() {
        var expired = inProgress("s1", "ana", DAY1, "L:2", "L:0");
        expired.closeIfExpired(DAY1.plus(GradedSimulacros.LIMIT).plusSeconds(5));

        Performance p = Performance.of(List.of(expired), 1);

        assertEquals(1, p.simulacros());
        assertEquals(DAY1.plus(GradedSimulacros.LIMIT), p.evolution().get(0).submittedAt());
    }

    // ---- HU07.2: competencias

    @Test
    void elPorcentajeDeUnaCompetenciaCuentaLasSinResponderComoIncorrectas() {
        // Lectura: 4 presentadas, 3 respondidas, 2 acertadas -> 2/4 = 50 %, no 2/3
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "Lectura:2", "Lectura:2", "Lectura:0", "Lectura:-1")), 1);

        CompetencePerformance lectura = competence(p, "Lectura");
        assertEquals(4, lectura.total());
        assertEquals(3, lectura.answered());
        assertEquals(2, lectura.correct());
        assertEquals(50.0, lectura.percentage());
    }

    @Test
    void acumulaLaMismaCompetenciaEntreSimulacros() {
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "Lectura:2", "Lectura:0"),
                graded("s2", "ana", DAY2, "Lectura:2", "Lectura:2")), 1);

        CompetencePerformance lectura = competence(p, "Lectura");
        assertEquals(4, lectura.total());
        assertEquals(3, lectura.correct());
        assertEquals(1, p.competences().size());
    }

    @Test
    void agrupaLaCompetenciaSinImportarMayusculasNiEspacios() {
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "Lectura crítica:2", " lectura crítica :2", "LECTURA CRÍTICA:0")), 1);

        assertEquals(1, p.competences().size());
        assertEquals(3, p.competences().get(0).total());
    }

    @Test
    void lasPreguntasSinCompetenciaNoSeAgrupan() {
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1, ":2", "  :2", "Lectura:2")), 1);

        assertEquals(List.of("Lectura"), p.competences().stream().map(CompetencePerformance::competence).toList());
        assertEquals(100.0, p.average(), "pero esas preguntas sí cuentan en el puntaje del simulacro");
    }

    @Test
    void lasCompetenciasVanEnOrdenAlfabetico() {
        Performance p = Performance.of(List.of(
                graded("s1", "ana", DAY1, "Razonamiento:2", "Ciudadanas:2", "Lectura:2")), 1);

        assertEquals(List.of("Ciudadanas", "Lectura", "Razonamiento"),
                p.competences().stream().map(CompetencePerformance::competence).toList());
    }

    @Test
    void unaCompetenciaSoloSeEvaluaSiAlcanzaElMinimoDeRespondidas() {
        // Con mínimo 3: Lectura tiene 3 respondidas (se evalúa); Ciudadanas 2 respondidas de 4 (no)
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Lectura:2", "Lectura:2", "Lectura:0",
                "Ciudadanas:2", "Ciudadanas:2", "Ciudadanas:-1", "Ciudadanas:-1")), 3);

        assertTrue(competence(p, "Lectura").evaluated());
        assertFalse(competence(p, "Ciudadanas").evaluated());
    }

    @Test
    void elMinimoSeCuentaSobreRespondidasNoSobrePresentadas() {
        // 5 presentadas pero solo 1 respondida: con mínimo 2 no se evalúa
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Lectura:2", "Lectura:-1", "Lectura:-1", "Lectura:-1", "Lectura:-1")), 2);

        assertFalse(competence(p, "Lectura").evaluated());
    }

    @Test
    void destacaLaMejorYLaPeorEntreLasEvaluadas() {
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Lectura:2", "Lectura:2",         // 100 %
                "Ciudadanas:2", "Ciudadanas:0",   // 50 %
                "Razonamiento:0", "Razonamiento:0")), 2); // 0 %

        assertEquals("Lectura", p.strongest().competence());
        assertEquals("Razonamiento", p.weakest().competence());
    }

    @Test
    void unaCompetenciaSinEvaluarNoPuedeSerLaMejorNiLaPeor() {
        // Inglés tiene 100 % pero con una sola respondida y mínimo 2: no cuenta
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Inglés:2",
                "Lectura:2", "Lectura:0",
                "Ciudadanas:2", "Ciudadanas:2")), 2);

        assertEquals("Ciudadanas", p.strongest().competence());
        assertEquals("Lectura", p.weakest().competence());
    }

    @Test
    void conUnaSolaCompetenciaEvaluadaNoHayNadaQueContrastar() {
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1, "Lectura:2", "Lectura:2")), 2);

        assertNull(p.strongest());
        assertNull(p.weakest());
    }

    @Test
    void siTodasEstanIgualNoSeDestacaNinguna() {
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Lectura:2", "Lectura:0", "Ciudadanas:2", "Ciudadanas:0")), 2);

        assertNull(p.strongest());
        assertNull(p.weakest());
    }

    @Test
    void unEmpateEntreLasMejoresSeResuelvePorOrdenAlfabetico() {
        Performance p = Performance.of(List.of(graded("s1", "ana", DAY1,
                "Razonamiento:2", "Razonamiento:2",
                "Ciudadanas:2", "Ciudadanas:2",
                "Lectura:0", "Lectura:0")), 2);

        assertEquals("Ciudadanas", p.strongest().competence());
        assertEquals("Lectura", p.weakest().competence());
    }

    @Test
    void elMinimoDebeSerAlMenosUno() {
        assertThrows(IllegalArgumentException.class, () -> Performance.of(List.of(), 0));
    }

    @Test
    void unDesempenoDeCompetenciaIncoherenteSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> new CompetencePerformance("L", 2, 3, 0, true));
        assertThrows(IllegalArgumentException.class, () -> new CompetencePerformance("L", 2, 1, 2, true));
        assertThrows(IllegalArgumentException.class, () -> new CompetencePerformance("L", 0, 0, 0, false));
    }
}

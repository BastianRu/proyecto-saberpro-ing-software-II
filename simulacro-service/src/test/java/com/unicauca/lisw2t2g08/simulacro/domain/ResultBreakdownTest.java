package com.unicauca.lisw2t2g08.simulacro.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Modifier;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Patrón Template Method: los pasos comunes se prueban una vez con cualquier variante y cada
 * variante se prueba solo en lo que la distingue, que es por qué agrupa.
 */
class ResultBreakdownTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    /** Una pregunta de prueba: competencia, tema, dificultad (puede ser null) y la opción marcada (-1 = sin responder). */
    private record Cell(String competence, String topic, DifficultyLevel difficulty, int option) { }

    private static Simulacro simulacro(String id, String student, boolean submit, Cell... cells) {
        List<ExamQuestion> questions = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) {
            questions.add(Questions.question("Q" + i, cells[i].competence(), cells[i].topic(), cells[i].difficulty()));
        }
        Simulacro s = new Simulacro(id, student, null, questions, Duration.ofMinutes(60), T0);
        for (int i = 0; i < cells.length; i++) {
            if (cells[i].option() >= 0) {
                s.answer("Q" + i, cells[i].option(), T0.plusSeconds(10)); // la opción 2 es la correcta
            }
        }
        if (submit) {
            s.submit(T0.plusSeconds(60));
        }
        return s;
    }

    /**
     * Seis preguntas con la misma información vista de tres maneras:
     * <pre>
     *   Q0 Lectura   Inferencias BAJA  acierta     Q3 Ciudadanas Gramática   BAJA  acierta
     *   Q1 Lectura   Inferencias ALTA  falla       Q4 Ciudadanas Inferencias BAJA  falla
     *   Q2 Lectura   Gramática   ALTA  acierta     Q5 Ciudadanas Gramática   (sin) acierta
     * </pre>
     */
    private static Simulacro sample() {
        return simulacro("s1", "ana", true,
                new Cell("Lectura", "Inferencias", DifficultyLevel.BAJA, 2),
                new Cell("Lectura", "Inferencias", DifficultyLevel.ALTA, 0),
                new Cell("Lectura", "Gramática", DifficultyLevel.ALTA, 2),
                new Cell("Ciudadanas", "Gramática", DifficultyLevel.BAJA, 2),
                new Cell("Ciudadanas", "Inferencias", DifficultyLevel.BAJA, 0),
                new Cell("Ciudadanas", "Gramática", null, 2));
    }

    private static List<String> summary(Breakdown b) {
        return b.groups().stream().map(g -> g.name() + " " + g.correct() + "/" + g.total()).toList();
    }

    // ---- cada variante: solo cambia por qué agrupa

    @Test
    void laVarianteDeCompetenciaAgrupaPorCompetencia() {
        Breakdown b = new CompetenceBreakdown().breakdown(List.of(sample()), 1);

        assertEquals("competencia", b.dimension());
        assertEquals(List.of("Ciudadanas 2/3", "Lectura 2/3"), summary(b));
    }

    @Test
    void laVarianteDeTemaAgrupaPorTema() {
        Breakdown b = new TopicBreakdown().breakdown(List.of(sample()), 1);

        assertEquals("tema", b.dimension());
        assertEquals(List.of("Gramática 3/3", "Inferencias 1/3"), summary(b));
    }

    @Test
    void laVarianteDeDificultadAgrupaPorDificultadYOmiteLasQueNoLaTienen() {
        Breakdown b = new DifficultyBreakdown().breakdown(List.of(sample()), 1);

        assertEquals("dificultad", b.dimension());
        // Q5 no tiene dificultad informada: no se agrupa
        assertEquals(List.of("ALTA 1/2", "BAJA 2/3"), summary(b));
    }

    @Test
    void laMismaInformacionDaDesglosesDistintosSegunLaVariante() {
        List<Simulacro> data = List.of(sample());

        assertTrue(!summary(new CompetenceBreakdown().breakdown(data, 1))
                .equals(summary(new TopicBreakdown().breakdown(data, 1))));
    }

    // ---- pasos comunes: valen para cualquier variante

    @Test
    void elMetodoPlantillaNoSePuedeRedefinir() throws Exception {
        int modifiers = ResultBreakdown.class.getMethod("breakdown", Collection.class, int.class).getModifiers();

        assertTrue(Modifier.isFinal(modifiers), "breakdown debe ser final: las subclases solo varían groupOf");
    }

    @Test
    void ignoraLosSimulacrosSinCalificarEnCualquierVariante() {
        Simulacro running = simulacro("s2", "ana", false, new Cell("Lectura", "Inferencias", DifficultyLevel.BAJA, 2));

        for (ResultBreakdown variant : List.of(new CompetenceBreakdown(), new TopicBreakdown(), new DifficultyBreakdown())) {
            assertTrue(variant.breakdown(List.of(running), 1).groups().isEmpty(), variant.dimension());
        }
    }

    @Test
    void elMinimoDeRespondidasSeAplicaEnCualquierVariante() {
        // Gramática: 3 respondidas; Inferencias: 3 respondidas. Con mínimo 4 ninguno se evalúa
        Breakdown b = new TopicBreakdown().breakdown(List.of(sample()), 4);

        assertTrue(b.groups().stream().noneMatch(GroupPerformance::evaluated));
        assertNull(b.strongest());
        assertNull(b.weakest());
    }

    @Test
    void destacaElMejorYElPeorEnCualquierVariante() {
        Breakdown byTopic = new TopicBreakdown().breakdown(List.of(sample()), 1);

        assertEquals("Gramática", byTopic.strongest().name());   // 3 de 3
        assertEquals("Inferencias", byTopic.weakest().name());   // 1 de 3
    }

    @Test
    void unaPreguntaSinResponderCuentaComoIncorrectaEnCualquierVariante() {
        Simulacro s = simulacro("s3", "ana", true,
                new Cell("Lectura", "Inferencias", DifficultyLevel.BAJA, 2),
                new Cell("Lectura", "Inferencias", DifficultyLevel.BAJA, -1));

        GroupPerformance topic = new TopicBreakdown().breakdown(List.of(s), 1).groups().get(0);

        assertEquals(2, topic.total());
        assertEquals(1, topic.answered());
        assertEquals(1, topic.correct());
        assertEquals(50.0, topic.percentage());
    }

    @Test
    void elMinimoDebeSerAlMenosUno() {
        assertThrows(IllegalArgumentException.class, () -> new TopicBreakdown().breakdown(List.of(), 0));
    }

    @Test
    void unaVarianteNuevaSoloNecesitaDecirPorQueAgrupa() {
        // Una variante que agrupa por estudiante, definida aquí sin tocar el algoritmo común
        ResultBreakdown byStudent = new ResultBreakdown() {
            @Override
            protected String groupOf(Simulacro simulacro, ExamQuestion question) {
                return simulacro.studentLogin();
            }

            @Override
            public String dimension() {
                return "estudiante";
            }
        };
        Simulacro ana = simulacro("a", "ana", true, new Cell("L", "T", DifficultyLevel.BAJA, 2),
                new Cell("L", "T", DifficultyLevel.BAJA, 2));
        Simulacro beto = simulacro("b", "beto", true, new Cell("L", "T", DifficultyLevel.BAJA, 0),
                new Cell("L", "T", DifficultyLevel.BAJA, 0));

        Breakdown b = byStudent.breakdown(List.of(ana, beto), 1);

        assertEquals(List.of("ana 2/2", "beto 0/2"), summary(b));
        assertEquals("ana", b.strongest().name());
        assertEquals("beto", b.weakest().name());
    }

    @Test
    void unaVarianteQueNoAgrupaNadaDaUnDesgloseVacio() {
        ResultBreakdown none = new ResultBreakdown() {
            @Override
            protected String groupOf(Simulacro simulacro, ExamQuestion question) {
                return null;
            }

            @Override
            public String dimension() {
                return "nada";
            }
        };

        assertTrue(none.breakdown(List.of(sample()), 1).groups().isEmpty());
    }

    // ---- la fábrica de variantes

    @Test
    void laDimensionEligeLaVarianteSinDistinguirMayusculas() {
        assertTrue(BreakdownDimension.parse(" Tema ").create() instanceof TopicBreakdown);
        assertTrue(BreakdownDimension.parse("COMPETENCIA").create() instanceof CompetenceBreakdown);
        assertTrue(BreakdownDimension.parse("dificultad").create() instanceof DifficultyBreakdown);
    }

    @Test
    void unaDimensionInvalidaOAusenteSeRechazaYDiceCualesHay() {
        for (String text : new String[] {null, "", "  ", "color"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> BreakdownDimension.parse(text));
            assertTrue(e.getMessage().contains("competencia") && e.getMessage().contains("tema")
                    && e.getMessage().contains("dificultad"), e.getMessage());
        }
    }
}

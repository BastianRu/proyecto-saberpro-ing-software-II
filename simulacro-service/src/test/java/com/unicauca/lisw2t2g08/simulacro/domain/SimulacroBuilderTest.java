package com.unicauca.lisw2t2g08.simulacro.domain;

import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.many;
import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.question;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

/** Armado del simulacro: casos válidos, selección sin repetir y casos inválidos. */
class SimulacroBuilderTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");

    // Builder con todos los pasos obligatorios dados; cada prueba cambia solo lo que quiere probar
    private static SimulacroBuilder complete() {
        return new SimulacroBuilder(new Random(7)).forStudent("ana").withQuantity(5)
                .withTimeLimit(Duration.ofMinutes(60)).createdAt(NOW);
    }

    @Test
    void construyeUnSimulacroCompletoConLaCantidadPedida() {
        Simulacro s = complete().build(many(20, "Lectura", "Tema 1", DifficultyLevel.MEDIA));

        assertEquals("ana", s.studentLogin());
        assertEquals(5, s.quantity());
        assertEquals(Duration.ofMinutes(60), s.timeLimit());
        assertEquals(NOW, s.createdAt());
        assertTrue(s.filter().isEmpty());
        assertEquals(36, s.id().length(), "el id es un UUID");
    }

    @Test
    void noRepiteNingunaPregunta() {
        Simulacro s = complete().withQuantity(20).build(many(20, "Lectura", "Tema 1", DifficultyLevel.MEDIA));

        Set<String> ids = s.questions().stream().map(ExamQuestion::id).collect(Collectors.toSet());
        assertEquals(20, ids.size());
    }

    @Test
    void soloEligePreguntasQueCumplenElFiltro() {
        List<ExamQuestion> candidates = new ArrayList<>(many(10, "Lectura", "T1", DifficultyLevel.MEDIA));
        List<ExamQuestion> otras = many(10, "Razonamiento", "T2", DifficultyLevel.ALTA).stream()
                .map(q -> question("Q" + q.id(), "Razonamiento", "T2", DifficultyLevel.ALTA)).toList();
        candidates.addAll(otras);

        Simulacro s = complete().withFilter(new SimulacroFilter("lectura", null, null)).withQuantity(10)
                .build(candidates);

        assertTrue(s.questions().stream().allMatch(q -> q.competence().equals("Lectura")));
    }

    @Test
    void losFiltrosCombinadosSeAplicanJuntos() {
        List<ExamQuestion> candidates = List.of(
                question("P-001", "Lectura", "T1", DifficultyLevel.MEDIA),
                question("P-002", "Lectura", "T1", DifficultyLevel.ALTA),
                question("P-003", "Lectura", "T2", DifficultyLevel.ALTA),
                question("P-004", "Razonamiento", "T1", DifficultyLevel.ALTA));

        Simulacro s = complete().withFilter(new SimulacroFilter("Lectura", "T1", DifficultyLevel.ALTA))
                .withQuantity(1).build(candidates);

        assertEquals("P-002", s.questions().get(0).id());
    }

    @Test
    void unaPreguntaRepetidaPorElBancoCuentaUnaSolaVez() {
        ExamQuestion p = question("P-001", "Lectura", "T1", DifficultyLevel.MEDIA);

        assertThrows(InsufficientQuestionsException.class, () -> complete().withQuantity(2).build(List.of(p, p)));
    }

    @Test
    void siNoAlcanzanLasPreguntasInformaCuantasHay() {
        InsufficientQuestionsException e = assertThrows(InsufficientQuestionsException.class,
                () -> complete().withQuantity(10).build(many(4, "Lectura", "T1", DifficultyLevel.MEDIA)));

        assertEquals(10, e.getRequested());
        assertEquals(4, e.getAvailable());
    }

    @Test
    void lasQueNoCumplenElFiltroNoCuentanComoDisponibles() {
        InsufficientQuestionsException e = assertThrows(InsufficientQuestionsException.class,
                () -> complete().withFilter(new SimulacroFilter(null, null, DifficultyLevel.BAJA)).withQuantity(3)
                        .build(many(10, "Lectura", "T1", DifficultyLevel.ALTA)));

        assertEquals(0, e.getAvailable());
    }

    @Test
    void conExactamenteLasDisponiblesSiAlcanza() {
        Simulacro s = complete().withQuantity(4).build(many(4, "Lectura", "T1", DifficultyLevel.MEDIA));

        assertEquals(4, s.quantity());
    }

    @Test
    void conLaMismaSemillaLaSeleccionEsReproducible() {
        List<ExamQuestion> candidates = many(30, "Lectura", "T1", DifficultyLevel.MEDIA);

        List<String> first = ids(new SimulacroBuilder(new Random(42)), candidates);
        List<String> second = ids(new SimulacroBuilder(new Random(42)), candidates);
        List<String> other = ids(new SimulacroBuilder(new Random(43)), candidates);

        assertEquals(first, second);
        assertNotEquals(first, other, "otra semilla debe dar otro sorteo");
    }

    private static List<String> ids(SimulacroBuilder builder, List<ExamQuestion> candidates) {
        return builder.forStudent("ana").withQuantity(5).withTimeLimit(Duration.ofMinutes(60)).createdAt(NOW)
                .build(candidates).questions().stream().map(ExamQuestion::id).toList();
    }

    @Test
    void unCriterioNuevoSeEnchufaSinCambiarElBuilder() {
        // Estrategia definida en la prueba: solo preguntas con número par
        SelectionCriterion pares = q -> Integer.parseInt(q.id().substring(2)) % 2 == 0;

        Simulacro s = complete().withCriterion(pares).withQuantity(5)
                .build(many(20, "Lectura", "T1", DifficultyLevel.MEDIA));

        assertTrue(s.questions().stream().allMatch(pares::matches));
    }

    @Test
    void sinEstudianteNoSeConstruye() {
        SimulacroBuilder builder = new SimulacroBuilder(new Random()).withQuantity(5)
                .withTimeLimit(Duration.ofMinutes(60)).createdAt(NOW);

        assertThrows(IllegalArgumentException.class, () -> builder.build(many(10, "L", "T", DifficultyLevel.BAJA)));
    }

    @Test
    void sinCantidadNoSeConstruye() {
        assertThrows(IllegalArgumentException.class,
                () -> complete().withQuantity(null).build(many(10, "L", "T", DifficultyLevel.BAJA)));
    }

    @Test
    void laCantidadDebeSerPositiva() {
        assertThrows(IllegalArgumentException.class, () -> complete().withQuantity(0).ensureComplete());
        assertThrows(IllegalArgumentException.class, () -> complete().withQuantity(-3).ensureComplete());
    }

    @Test
    void sinTiempoMaximoONoPositivoNoSeConstruye() {
        assertThrows(IllegalArgumentException.class, () -> complete().withTimeLimit(null).ensureComplete());
        assertThrows(IllegalArgumentException.class, () -> complete().withTimeLimit(Duration.ZERO).ensureComplete());
        assertThrows(IllegalArgumentException.class,
                () -> complete().withTimeLimit(Duration.ofMinutes(-1)).ensureComplete());
    }

    @Test
    void sinFechaDeGeneracionNoSeConstruye() {
        assertThrows(IllegalArgumentException.class, () -> complete().createdAt(null).ensureComplete());
    }

    @Test
    void sinCandidatosNulosNoSeConstruye() {
        assertThrows(IllegalArgumentException.class, () -> complete().build(null));
    }

    @Test
    void unBuilderCompletoPasaLaComprobacionPrevia() {
        complete().ensureComplete(); // no lanza
    }

    @Test
    void elBuilderExigeFuenteDeAzarYCriterioNoNulo() {
        assertThrows(IllegalArgumentException.class, () -> new SimulacroBuilder(null));
        assertThrows(IllegalArgumentException.class, () -> complete().withCriterion(null));
    }
}

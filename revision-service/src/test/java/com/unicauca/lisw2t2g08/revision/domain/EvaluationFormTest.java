package com.unicauca.lisw2t2g08.revision.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Reglas del formato de evaluación (HU05.3): completo, sin repetidos, valoraciones entre 1 y 5. */
class EvaluationFormTest {

    private static List<CriterionRating> allWith(int rating) {
        return new ArrayList<>(Arrays.stream(EvaluationCriterion.values())
                .map(c -> new CriterionRating(c, rating, null)).toList());
    }

    @Test
    void elFormatoPideLosCuatroCriteriosDelEnunciado() {
        assertEquals(List.of("CLARIDAD", "DISTRACTORES", "COHERENCIA", "CORRECCION_CONCEPTUAL"),
                Arrays.stream(EvaluationCriterion.values()).map(Enum::name).toList());
        assertTrue(Arrays.stream(EvaluationCriterion.values()).noneMatch(c -> c.label().isBlank()));
    }

    @Test
    void unFormatoCompletoSeAcepta() {
        EvaluationForm form = EvaluationForm.of(allWith(3));

        assertEquals(4, form.ratings().size());
        assertEquals(3, form.ratingOf(EvaluationCriterion.COHERENCIA).rating());
    }

    @Test
    void lasValoracionesQuedanEnElOrdenDeLosCriteriosSeaCualSeaElDeEntrada() {
        List<CriterionRating> shuffled = allWith(3);
        Collections.reverse(shuffled);

        EvaluationForm form = EvaluationForm.of(shuffled);

        assertEquals(List.of(EvaluationCriterion.values()),
                form.ratings().stream().map(CriterionRating::criterion).toList());
    }

    @Test
    void sinValoracionesNoHayFormato() {
        assertThrows(IllegalArgumentException.class, () -> EvaluationForm.of(null));
        assertThrows(IllegalArgumentException.class, () -> EvaluationForm.of(List.of()));
    }

    @Test
    void siFaltaUnCriterioElMensajeDiceCual() {
        List<CriterionRating> incomplete = allWith(4);
        incomplete.removeIf(r -> r.criterion() == EvaluationCriterion.DISTRACTORES);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> EvaluationForm.of(incomplete));

        assertTrue(e.getMessage().contains("DISTRACTORES"), e.getMessage());
        assertTrue(!e.getMessage().contains("CLARIDAD"), "no debe acusar de faltar lo que sí está: " + e.getMessage());
    }

    @Test
    void unCriterioRepetidoSeRechaza() {
        List<CriterionRating> repeated = allWith(4);
        repeated.add(new CriterionRating(EvaluationCriterion.CLARIDAD, 2, null));

        assertThrows(IllegalArgumentException.class, () -> EvaluationForm.of(repeated));
    }

    @Test
    void unaValoracionNulaSeRechazaConUnaExplicacionNoConUnNullPointer() {
        List<CriterionRating> withNull = allWith(4);
        withNull.set(0, null);

        assertThrows(IllegalArgumentException.class, () -> EvaluationForm.of(withNull));
    }

    @Test
    void elConstructorPublicoTampocoAdmiteUnFormatoIncompleto() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvaluationForm(List.of(new CriterionRating(EvaluationCriterion.CLARIDAD, 5, null))));
    }

    @Test
    void laValoracionDebeEstarEntreUnoYCinco() {
        assertThrows(IllegalArgumentException.class, () -> new CriterionRating(EvaluationCriterion.CLARIDAD, 0, null));
        assertThrows(IllegalArgumentException.class, () -> new CriterionRating(EvaluationCriterion.CLARIDAD, 6, null));
        assertEquals(1, new CriterionRating(EvaluationCriterion.CLARIDAD, 1, null).rating());
        assertEquals(5, new CriterionRating(EvaluationCriterion.CLARIDAD, 5, null).rating());
    }

    @Test
    void laValoracionNecesitaSuCriterio() {
        assertThrows(IllegalArgumentException.class, () -> new CriterionRating(null, 3, null));
    }

    @Test
    void lasObservacionesSonOpcionalesYSeLimpian() {
        assertNull(new CriterionRating(EvaluationCriterion.CLARIDAD, 3, null).observations());
        assertNull(new CriterionRating(EvaluationCriterion.CLARIDAD, 3, "   ").observations());
        assertEquals("Ambigua", new CriterionRating(EvaluationCriterion.CLARIDAD, 3, "  Ambigua ").observations());
    }
}

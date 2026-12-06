package com.unicauca.lisw2t2g08.simulacro.domain;

import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.question;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Una prueba por cada estrategia de selección y por el filtro que las genera. */
class SelectionCriterionTest {

    private final ExamQuestion lectura = question("P-001", "Lectura crítica", "Inferencias", DifficultyLevel.MEDIA);

    @Test
    void competenciaIgnoraMayusculasYEspaciosDeLosExtremos() {
        assertTrue(new CompetenceCriterion("  lectura CRÍTICA ").matches(lectura));
        assertFalse(new CompetenceCriterion("Razonamiento").matches(lectura));
    }

    @Test
    void temaIgnoraMayusculasYEspaciosDeLosExtremos() {
        assertTrue(new TopicCriterion(" inferencias").matches(lectura));
        assertFalse(new TopicCriterion("Gramática").matches(lectura));
    }

    @Test
    void dificultadComparaElNivelExacto() {
        assertTrue(new DifficultyCriterion(DifficultyLevel.MEDIA).matches(lectura));
        assertFalse(new DifficultyCriterion(DifficultyLevel.ALTA).matches(lectura));
    }

    @Test
    void unaPreguntaSinDificultadNoCumpleUnCriterioDeDificultad() {
        ExamQuestion sinNivel = question("P-002", "Lectura crítica", "Inferencias", null);
        assertFalse(new DifficultyCriterion(DifficultyLevel.BAJA).matches(sinNivel));
    }

    @Test
    void losCriteriosRechazanValoresVacios() {
        assertThrows(IllegalArgumentException.class, () -> new CompetenceCriterion(" "));
        assertThrows(IllegalArgumentException.class, () -> new TopicCriterion(null));
        assertThrows(IllegalArgumentException.class, () -> new DifficultyCriterion(null));
    }

    @Test
    void elFiltroSinRestriccionesNoGeneraCriterios() {
        assertTrue(SimulacroFilter.none().isEmpty());
        assertTrue(SimulacroFilter.none().criteria().isEmpty());
    }

    @Test
    void elFiltroGeneraUnCriterioPorCadaRestriccionInformada() {
        SimulacroFilter filter = new SimulacroFilter("Lectura crítica", null, DifficultyLevel.ALTA);

        assertEquals(2, filter.criteria().size());
        assertFalse(filter.isEmpty());
    }

    @Test
    void elFiltroTrataElTextoEnBlancoComoSinRestriccion() {
        SimulacroFilter filter = new SimulacroFilter("  ", "", null);

        assertNull(filter.competence());
        assertNull(filter.topic());
        assertTrue(filter.isEmpty());
    }
}

package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.ArrayList;
import java.util.List;

/**
 * Filtros que el estudiante eligió al pedir el simulacro. Pueden darse solos o combinados; un
 * valor nulo o en blanco significa «sin restricción». Se guarda en el simulacro para mostrarlo
 * luego en el historial (HU06.3).
 *
 * @param competence competencia, o null.
 * @param topic      tema, o null.
 * @param difficulty dificultad, o null.
 */
public record SimulacroFilter(String competence, String topic, DifficultyLevel difficulty) {

    /** Normaliza los textos en blanco a null para que «sin filtro» tenga una sola representación. */
    public SimulacroFilter {
        competence = blankToNull(competence);
        topic = blankToNull(topic);
    }

    /** @return filtro sin restricciones: cualquier pregunta publicada sirve. */
    public static SimulacroFilter none() {
        return new SimulacroFilter(null, null, null);
    }

    /** @return true si no restringe nada. */
    public boolean isEmpty() {
        return competence == null && topic == null && difficulty == null;
    }

    /**
     * Traduce el filtro a estrategias de selección. Un criterio nuevo en el filtro se agrega aquí;
     * el armado del simulacro no cambia.
     *
     * @return un criterio por cada restricción informada.
     */
    public List<SelectionCriterion> criteria() {
        List<SelectionCriterion> criteria = new ArrayList<>();
        if (competence != null) {
            criteria.add(new CompetenceCriterion(competence));
        }
        if (topic != null) {
            criteria.add(new TopicCriterion(topic));
        }
        if (difficulty != null) {
            criteria.add(new DifficultyCriterion(difficulty));
        }
        return criteria;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

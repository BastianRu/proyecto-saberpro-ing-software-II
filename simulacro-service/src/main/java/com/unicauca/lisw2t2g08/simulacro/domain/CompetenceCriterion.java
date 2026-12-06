package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.Locale;

/**
 * Estrategia: solo preguntas de una competencia. Compara sin distinguir mayúsculas ni espacios
 * en los extremos, igual que la búsqueda del Banco.
 *
 * @param competence competencia buscada.
 */
public record CompetenceCriterion(String competence) implements SelectionCriterion {

    public CompetenceCriterion {
        if (competence == null || competence.isBlank()) {
            throw new IllegalArgumentException("La competencia del criterio es obligatoria");
        }
    }

    @Override
    public boolean matches(ExamQuestion question) {
        return normalize(competence).equals(normalize(question.competence()));
    }

    static String normalize(String text) {
        return text.trim().toLowerCase(Locale.ROOT);
    }
}

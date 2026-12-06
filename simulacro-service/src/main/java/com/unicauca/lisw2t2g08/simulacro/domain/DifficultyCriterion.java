package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Estrategia: solo preguntas de un nivel de dificultad.
 *
 * @param difficulty nivel buscado.
 */
public record DifficultyCriterion(DifficultyLevel difficulty) implements SelectionCriterion {

    public DifficultyCriterion {
        if (difficulty == null) {
            throw new IllegalArgumentException("La dificultad del criterio es obligatoria");
        }
    }

    @Override
    public boolean matches(ExamQuestion question) {
        return difficulty == question.difficulty();
    }
}

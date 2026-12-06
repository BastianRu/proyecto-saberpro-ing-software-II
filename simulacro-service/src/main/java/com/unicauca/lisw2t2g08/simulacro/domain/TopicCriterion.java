package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Estrategia: solo preguntas de un tema. Misma comparación que {@link CompetenceCriterion}.
 *
 * @param topic tema buscado.
 */
public record TopicCriterion(String topic) implements SelectionCriterion {

    public TopicCriterion {
        if (topic == null || topic.isBlank()) {
            throw new IllegalArgumentException("El tema del criterio es obligatorio");
        }
    }

    @Override
    public boolean matches(ExamQuestion question) {
        return CompetenceCriterion.normalize(topic).equals(CompetenceCriterion.normalize(question.topic()));
    }
}

package com.unicauca.lisw2t2g08.simulacro.domain;

/** Variante del método plantilla: agrupa por dificultad. Las preguntas sin dificultad informada no se agrupan. */
public final class DifficultyBreakdown extends ResultBreakdown {

    @Override
    protected String groupOf(Simulacro simulacro, ExamQuestion question) {
        return question.difficulty() == null ? null : question.difficulty().name();
    }

    @Override
    public String dimension() {
        return "dificultad";
    }
}

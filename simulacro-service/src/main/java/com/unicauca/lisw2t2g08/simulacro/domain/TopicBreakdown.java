package com.unicauca.lisw2t2g08.simulacro.domain;

/** Variante del método plantilla: agrupa por tema. */
public final class TopicBreakdown extends ResultBreakdown {

    @Override
    protected String groupOf(Simulacro simulacro, ExamQuestion question) {
        return question.topic();
    }

    @Override
    public String dimension() {
        return "tema";
    }
}

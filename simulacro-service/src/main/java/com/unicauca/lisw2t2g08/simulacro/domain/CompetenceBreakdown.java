package com.unicauca.lisw2t2g08.simulacro.domain;

/** Variante del método plantilla: agrupa por competencia (HU07.2 y HU07.3). */
public final class CompetenceBreakdown extends ResultBreakdown {

    @Override
    protected String groupOf(Simulacro simulacro, ExamQuestion question) {
        return question.competence();
    }

    @Override
    public String dimension() {
        return "competencia";
    }
}

package com.unicauca.lisw2t2g08.domain;

/** Dictamen de un revisor sobre una pregunta. */
public enum ReviewDecision {
    APROBAR("Aprobar"),
    RECHAZAR("Rechazar");

    private final String label;

    ReviewDecision(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}

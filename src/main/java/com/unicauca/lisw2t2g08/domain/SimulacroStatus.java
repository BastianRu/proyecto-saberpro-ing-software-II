package com.unicauca.lisw2t2g08.domain;

/** Estado de un simulacro, tal como lo informa simulacro-service. */
public enum SimulacroStatus {
    EN_CURSO("En curso"),
    CALIFICADO("Calificado");

    private final String label;

    SimulacroStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}

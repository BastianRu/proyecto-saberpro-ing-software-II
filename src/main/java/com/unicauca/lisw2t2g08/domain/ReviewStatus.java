package com.unicauca.lisw2t2g08.domain;

/** Estado de una revision por pares, tal como lo informa revision-service. */
public enum ReviewStatus {
    PENDIENTE("Pendiente"),
    EN_CURSO("En curso"),
    COMPLETADA("Completada"),
    CANCELADA("Cancelada");

    private final String label;

    ReviewStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}

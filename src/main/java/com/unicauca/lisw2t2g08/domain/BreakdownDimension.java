package com.unicauca.lisw2t2g08.domain;

/** Dimensión por la que se desglosan las estadísticas propias; {@code code} es el valor que entiende el servicio. */
public enum BreakdownDimension {
    COMPETENCIA("competencia", "Competencia"),
    TEMA("tema", "Tema"),
    DIFICULTAD("dificultad", "Dificultad");

    private final String code;
    private final String label;

    BreakdownDimension(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }
}

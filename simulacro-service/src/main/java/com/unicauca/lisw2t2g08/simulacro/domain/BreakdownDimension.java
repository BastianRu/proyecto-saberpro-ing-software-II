package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Dimensiones por las que se puede desglosar el desempeño. Es la fábrica que elige la variante del
 * {@link ResultBreakdown} según lo que pide el cliente, sin que el servicio ni el controlador
 * conozcan las subclases.
 */
public enum BreakdownDimension {
    COMPETENCIA(CompetenceBreakdown::new),
    TEMA(TopicBreakdown::new),
    DIFICULTAD(DifficultyBreakdown::new);

    private final Supplier<ResultBreakdown> factory;

    BreakdownDimension(Supplier<ResultBreakdown> factory) {
        this.factory = factory;
    }

    /** @return una instancia de la variante que desglosa por esta dimensión. */
    public ResultBreakdown create() {
        return factory.get();
    }

    /**
     * @param text nombre de la dimensión, sin distinguir mayúsculas ni espacios en los extremos.
     * @throws IllegalArgumentException si no es una dimensión conocida.
     */
    public static BreakdownDimension parse(String text) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("Falta la dimensión del desglose (use " + names() + ")");
        }
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Dimensión inválida: " + text + " (use " + names() + ")");
        }
    }

    private static String names() {
        return String.join(", ", Arrays.stream(values()).map(d -> d.name().toLowerCase(Locale.ROOT)).toList());
    }
}

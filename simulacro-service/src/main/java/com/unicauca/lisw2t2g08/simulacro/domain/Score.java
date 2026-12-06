package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Puntaje de un simulacro calificado: preguntas acertadas sobre el total. Una pregunta sin
 * responder cuenta como incorrecta.
 *
 * @param correct preguntas acertadas.
 * @param total   preguntas del simulacro.
 */
public record Score(int correct, int total) {

    public Score {
        if (total <= 0 || correct < 0 || correct > total) {
            throw new IllegalArgumentException("Puntaje inválido: " + correct + " de " + total);
        }
    }

    /** @return porcentaje de aciertos entre 0 y 100, con un decimal. */
    public double percentage() {
        return Math.round(correct * 1000.0 / total) / 10.0;
    }
}

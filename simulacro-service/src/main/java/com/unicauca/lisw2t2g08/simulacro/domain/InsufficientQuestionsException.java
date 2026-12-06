package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * No hay suficientes preguntas publicadas que cumplan los filtros. Informa cuántas se pidieron y
 * cuántas hay, y el simulacro no se genera. La API responde 422.
 */
public class InsufficientQuestionsException extends RuntimeException {

    private final int requested;
    private final int available;

    public InsufficientQuestionsException(int requested, int available) {
        super("No hay suficientes preguntas publicadas: se pidieron " + requested + " y hay " + available);
        this.requested = requested;
        this.available = available;
    }

    /** @return cantidad que pidió el estudiante. */
    public int getRequested() {
        return requested;
    }

    /** @return cantidad de preguntas publicadas que cumplen los filtros. */
    public int getAvailable() {
        return available;
    }
}

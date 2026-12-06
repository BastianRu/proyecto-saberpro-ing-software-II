package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * El simulacro ya no admite cambios: fue calificado o se agotó su tiempo máximo. La API responde 409.
 */
public class SimulacroClosedException extends RuntimeException {
    public SimulacroClosedException(String message) {
        super(message);
    }
}

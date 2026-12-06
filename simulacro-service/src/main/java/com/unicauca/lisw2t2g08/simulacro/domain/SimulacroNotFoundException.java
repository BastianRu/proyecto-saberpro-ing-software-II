package com.unicauca.lisw2t2g08.simulacro.domain;

/** No existe un simulacro con ese identificador. La API responde 404. */
public class SimulacroNotFoundException extends RuntimeException {
    public SimulacroNotFoundException(String id) {
        super("No existe el simulacro " + id);
    }
}

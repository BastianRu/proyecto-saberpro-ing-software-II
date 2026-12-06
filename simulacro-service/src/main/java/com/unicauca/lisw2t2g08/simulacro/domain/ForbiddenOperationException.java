package com.unicauca.lisw2t2g08.simulacro.domain;

/** El usuario autenticado no tiene permiso para la operación. La API responde 403. */
public class ForbiddenOperationException extends RuntimeException {
    public ForbiddenOperationException(String message) {
        super(message);
    }
}

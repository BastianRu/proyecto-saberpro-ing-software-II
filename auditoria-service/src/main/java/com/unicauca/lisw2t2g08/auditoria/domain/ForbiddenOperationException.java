package com.unicauca.lisw2t2g08.auditoria.domain;

/** El usuario autenticado no tiene el rol que exige la operación. */
public class ForbiddenOperationException extends RuntimeException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}

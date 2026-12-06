package com.unicauca.lisw2t2g08.service;

import java.util.List;

/**
 * Se lanza cuando banco-service rechaza una pregunta (HTTP 422) porque incumple
 * alguna regla de la validacion estructural (HE 3). La validacion vive en el
 * servicio; el cliente solo recibe la lista de errores para mostrarlos de una vez.
 */
public class ValidationException extends RuntimeException {

    private final List<String> errors;

    public ValidationException(List<String> errors) {
        super(String.join("; ", errors));
        this.errors = List.copyOf(errors);
    }

    public List<String> getErrors() {
        return errors;
    }
}

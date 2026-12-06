package com.unicauca.lisw2t2g08.auditoria.adapter.in.rest;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.unicauca.lisw2t2g08.auditoria.domain.ForbiddenOperationException;

/** Traduce las excepciones del servicio al mismo formato de error que usan los demás servicios. */
@RestControllerAdvice
public class RestExceptionHandler {

    public record ErrorBody(String message, List<String> errors) {
    }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ErrorBody> forbidden(ForbiddenOperationException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorBody(e.getMessage(), List.of()));
    }
}

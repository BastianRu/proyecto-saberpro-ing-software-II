package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.InsufficientQuestionsException;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroClosedException;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroNotFoundException;

/** Traduce las excepciones del dominio y la aplicación a respuestas HTTP. */
@RestControllerAdvice
public class ApiExceptionHandler {

    public record ErrorResponse(String message, List<String> errors) { }

    /** Igual que ErrorResponse, más cuántas preguntas se pidieron y cuántas hay. */
    public record InsufficientResponse(String message, List<String> errors, int requested, int available) { }

    @ExceptionHandler(ForbiddenOperationException.class)
    public ResponseEntity<ErrorResponse> forbidden(ForbiddenOperationException e) {
        return build(HttpStatus.FORBIDDEN, e.getMessage());
    }

    @ExceptionHandler(SimulacroNotFoundException.class)
    public ResponseEntity<ErrorResponse> notFound(SimulacroNotFoundException e) {
        return build(HttpStatus.NOT_FOUND, e.getMessage());
    }

    // 409: el simulacro ya no admite cambios (calificado o tiempo agotado)
    @ExceptionHandler(SimulacroClosedException.class)
    public ResponseEntity<ErrorResponse> closed(SimulacroClosedException e) {
        return build(HttpStatus.CONFLICT, e.getMessage());
    }

    // 422: la solicitud es válida pero no se puede cumplir con las preguntas publicadas que existen
    @ExceptionHandler(InsufficientQuestionsException.class)
    public ResponseEntity<InsufficientResponse> insufficient(InsufficientQuestionsException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(
                new InsufficientResponse(e.getMessage(), List.of(), e.getRequested(), e.getAvailable()));
    }

    @ExceptionHandler(QuestionBankUnavailableException.class)
    public ResponseEntity<ErrorResponse> unavailable(QuestionBankUnavailableException e) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorResponse> badRequest(Exception e) {
        String message = e instanceof IllegalArgumentException ? e.getMessage() : "Solicitud mal formada";
        return build(HttpStatus.BAD_REQUEST, message);
    }

    private static ResponseEntity<ErrorResponse> build(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(message, List.of()));
    }
}

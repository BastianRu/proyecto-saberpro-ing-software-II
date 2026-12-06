package com.unicauca.lisw2t2g08.simulacro.application;

/** No se pudo contactar al Banco o respondió algo inesperado. La API responde 503. */
public class QuestionBankUnavailableException extends RuntimeException {
    public QuestionBankUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

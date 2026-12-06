package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Resultado de una pregunta en un simulacro calificado.
 *
 * @param questionId     pregunta evaluada.
 * @param selectedOption opción que marcó el estudiante, o null si no respondió.
 * @param correctOption  opción correcta.
 * @param correct        true si acertó; una pregunta sin responder nunca acierta.
 */
public record QuestionResult(String questionId, Integer selectedOption, int correctOption, boolean correct) {
}

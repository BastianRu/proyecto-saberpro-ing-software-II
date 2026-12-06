package com.unicauca.lisw2t2g08.simulacro.application.port.in;

import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;

/**
 * Datos del caso de uso «responder una pregunta de un simulacro».
 *
 * @param user        estudiante que responde.
 * @param simulacroId simulacro que está resolviendo.
 * @param questionId  pregunta que responde.
 * @param option      índice (desde 0) de la opción que marca.
 */
public record AnswerQuestionCommand(AuthenticatedUser user, String simulacroId, String questionId, Integer option) {
}

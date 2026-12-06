package com.unicauca.lisw2t2g08.simulacro.application.port.in;

import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;

/**
 * Datos del caso de uso «generar un simulacro». Los filtros llegan como texto tal cual los envía
 * el cliente; el caso de uso los interpreta y valida.
 *
 * @param user       estudiante que lo pide.
 * @param competence competencia, o null/vacía para no filtrar.
 * @param topic      tema, o null/vacío para no filtrar.
 * @param difficulty BAJA, MEDIA o ALTA, o null/vacía para no filtrar.
 * @param quantity   cantidad de preguntas que quiere.
 */
public record GenerateSimulacroCommand(AuthenticatedUser user, String competence, String topic,
                                       String difficulty, Integer quantity) {
}

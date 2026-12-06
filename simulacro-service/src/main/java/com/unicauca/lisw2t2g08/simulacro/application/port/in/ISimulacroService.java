package com.unicauca.lisw2t2g08.simulacro.application.port.in;

import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/**
 * Puerto de entrada: lo que el servicio ofrece al exterior. El adaptador REST depende de esta
 * interfaz y no de la implementación (DIP).
 */
public interface ISimulacroService {

    /**
     * HU06.1: genera y guarda un simulacro para un estudiante con preguntas publicadas elegidas al azar.
     *
     * @param command estudiante, filtros y cantidad.
     * @return el simulacro generado.
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException si el usuario no es estudiante.
     * @throws IllegalArgumentException si la cantidad o la dificultad son inválidas.
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.InsufficientQuestionsException si no hay suficientes preguntas.
     * @throws com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException si el Banco no responde.
     */
    Simulacro generate(GenerateSimulacroCommand command);
}

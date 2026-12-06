package com.unicauca.lisw2t2g08.simulacro.application.port.in;

import java.util.List;

import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/**
 * Puerto de entrada: lo que el servicio ofrece al exterior. El adaptador REST depende de esta
 * interfaz y no de la implementación (DIP).
 *
 * <p>Todas las operaciones son del estudiante dueño del simulacro: otro rol recibe
 * {@code ForbiddenOperationException}, y otro estudiante también.
 */
public interface ISimulacroService {

    /**
     * HU06.1: genera y guarda un simulacro para un estudiante con preguntas publicadas elegidas al azar.
     *
     * @param command estudiante, filtros y cantidad.
     * @return el simulacro generado, en curso.
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException si el usuario no es estudiante.
     * @throws IllegalArgumentException si la cantidad o la dificultad son inválidas.
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.InsufficientQuestionsException si no hay suficientes preguntas.
     * @throws com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException si el Banco no responde.
     */
    Simulacro generate(GenerateSimulacroCommand command);

    /**
     * HU06.2: consulta un simulacro propio. Si su tiempo ya se agotó, lo califica automáticamente
     * antes de devolverlo.
     *
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.SimulacroNotFoundException si no existe.
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException si no es estudiante o no es el dueño.
     */
    Simulacro get(AuthenticatedUser user, String simulacroId);

    /**
     * HU06.2: registra o reemplaza la respuesta a una pregunta mientras el simulacro está en curso.
     *
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.SimulacroClosedException si ya está calificado o se agotó el tiempo.
     * @throws IllegalArgumentException si la pregunta no es del simulacro o la opción no existe.
     */
    Simulacro answer(AnswerQuestionCommand command);

    /**
     * HU06.2: envía las respuestas y califica el simulacro; una pregunta sin responder cuenta como incorrecta.
     *
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.SimulacroClosedException si ya está calificado o se agotó el tiempo.
     */
    Simulacro submit(AuthenticatedUser user, String simulacroId);

    /**
     * HU06.3: lista los simulacros del estudiante, del más reciente al más antiguo. Los que ya
     * vencieron sin enviarse aparecen calificados, con la hora del vencimiento; este cierre no se
     * guarda aquí sino al abrir el simulacro, y el resultado es el mismo de todos modos.
     *
     * @throws com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException si el usuario no es estudiante.
     */
    List<Simulacro> history(AuthenticatedUser user);
}

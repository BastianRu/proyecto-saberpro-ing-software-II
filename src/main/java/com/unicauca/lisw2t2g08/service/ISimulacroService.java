package com.unicauca.lisw2t2g08.service;

import java.util.List;

import com.unicauca.lisw2t2g08.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.domain.Simulacro;
import com.unicauca.lisw2t2g08.domain.SimulacroSummary;

/**
 * Abstraccion de los simulacros para la capa de presentacion (HU06). La implementacion vigente
 * ({@code RestSimulacroClient}) la delega en simulacro-service, que aplica las reglas: solo preguntas
 * publicadas, tiempo maximo, calificacion automatica y que cada estudiante vea solo lo suyo.
 *
 * <p>Las operaciones lanzan {@link IllegalArgumentException} si la solicitud es invalida (por ejemplo,
 * pedir mas preguntas de las publicadas) e {@link IllegalStateException} con el mensaje del servicio
 * si la rechaza (por ejemplo, responder un simulacro ya calificado).
 */
public interface ISimulacroService {

    /**
     * Genera un simulacro con preguntas publicadas elegidas al azar.
     *
     * @param competence filtro opcional; {@code null} o vacio no filtra.
     * @param topic      filtro opcional.
     * @param difficulty filtro opcional.
     * @param quantity   cuantas preguntas tendra.
     * @return el simulacro en curso, con el tiempo que queda.
     */
    Simulacro generate(String competence, String topic, DifficultyLevel difficulty, int quantity);

    /** @return los simulacros del estudiante autenticado, del mas reciente al mas antiguo. */
    List<SimulacroSummary> history();

    /**
     * @param simulacroId identificador del simulacro.
     * @return el simulacro con su detalle; si el tiempo se agoto, el servicio ya lo califico.
     */
    Simulacro get(String simulacroId);

    /**
     * Guarda la opcion marcada en una pregunta de un simulacro en curso.
     *
     * @param optionIndex indice (desde 0) de la opcion marcada.
     * @return el simulacro actualizado.
     */
    Simulacro answer(String simulacroId, String questionId, int optionIndex);

    /** Envia las respuestas y califica. @return el simulacro calificado, con puntaje y aciertos. */
    Simulacro submit(String simulacroId);
}

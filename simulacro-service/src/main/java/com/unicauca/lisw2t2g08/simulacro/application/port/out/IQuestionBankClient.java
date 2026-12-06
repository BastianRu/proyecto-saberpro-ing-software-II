package com.unicauca.lisw2t2g08.simulacro.application.port.out;

import java.util.List;

import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/**
 * Puerto de salida hacia el Banco de Preguntas. El servicio depende de esta interfaz y no de
 * HTTP: en pruebas se reemplaza por un doble en memoria.
 */
public interface IQuestionBankClient {

    /**
     * Pide al Banco las preguntas en estado PUBLICADA que cumplan el filtro.
     *
     * @param filter      restricciones; el Banco las aplica, pero quien arma el simulacro las vuelve a comprobar.
     * @param bearerToken token del estudiante, que se reenvía al Banco.
     * @return las preguntas publicadas, posiblemente vacío.
     * @throws com.unicauca.lisw2t2g08.simulacro.application.QuestionBankUnavailableException si el Banco no responde o responde algo inesperado.
     */
    List<ExamQuestion> findPublished(SimulacroFilter filter, String bearerToken);
}

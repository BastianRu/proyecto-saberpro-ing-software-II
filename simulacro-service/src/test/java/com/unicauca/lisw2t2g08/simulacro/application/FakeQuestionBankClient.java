package com.unicauca.lisw2t2g08.simulacro.application;

import java.util.ArrayList;
import java.util.List;

import com.unicauca.lisw2t2g08.simulacro.application.port.out.IQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/**
 * Doble en memoria del Banco. No filtra a propósito: devuelve todo lo que se le cargó, para
 * comprobar que el dominio vuelve a aplicar los criterios aunque el Banco no lo haga.
 */
public class FakeQuestionBankClient implements IQuestionBankClient {

    public record Call(SimulacroFilter filter, String token) { }

    public final List<ExamQuestion> published = new ArrayList<>();
    public final List<Call> calls = new ArrayList<>();
    public RuntimeException failWith;

    @Override
    public List<ExamQuestion> findPublished(SimulacroFilter filter, String bearerToken) {
        calls.add(new Call(filter, bearerToken));
        if (failWith != null) {
            throw failWith;
        }
        return List.copyOf(published);
    }
}

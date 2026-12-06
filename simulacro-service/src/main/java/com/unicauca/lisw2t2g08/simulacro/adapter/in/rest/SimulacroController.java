package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import java.time.Instant;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.unicauca.lisw2t2g08.simulacro.adapter.in.security.BearerAuthFilter;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.ISimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/** Punto de entrada REST de Simulacros. Solo traduce HTTP <-> ISimulacroService. */
@RestController
@RequestMapping("/simulacros")
public class SimulacroController {

    public record GenerateRequest(String competence, String topic, String difficulty, Integer quantity) { }

    /** Pregunta tal como la ve el estudiante: sin la opción correcta ni la justificación. */
    public record QuestionView(String id, String name, String context, String statement, List<String> options,
                               String competence, String topic, String difficulty) {
        static QuestionView of(ExamQuestion q) {
            return new QuestionView(q.id(), q.name(), q.context(), q.statement(), q.options(),
                    q.competence(), q.topic(), q.difficulty() == null ? null : q.difficulty().name());
        }
    }

    public record FilterView(String competence, String topic, String difficulty) { }

    public record SimulacroResponse(String id, String student, Instant createdAt, long timeLimitSeconds,
                                    int quantity, FilterView filter, List<QuestionView> questions) {
        static SimulacroResponse of(Simulacro s) {
            return new SimulacroResponse(s.id(), s.studentLogin(), s.createdAt(), s.timeLimit().toSeconds(),
                    s.quantity(),
                    new FilterView(s.filter().competence(), s.filter().topic(),
                            s.filter().difficulty() == null ? null : s.filter().difficulty().name()),
                    s.questions().stream().map(QuestionView::of).toList());
        }
    }

    private final ISimulacroService service;

    public SimulacroController(ISimulacroService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SimulacroResponse generate(@RequestBody GenerateRequest request,
                                      @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return SimulacroResponse.of(service.generate(new GenerateSimulacroCommand(
                user, request.competence(), request.topic(), request.difficulty(), request.quantity())));
    }
}

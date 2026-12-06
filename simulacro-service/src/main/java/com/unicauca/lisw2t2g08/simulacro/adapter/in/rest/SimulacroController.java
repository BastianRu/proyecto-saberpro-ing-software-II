package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.unicauca.lisw2t2g08.simulacro.adapter.in.security.BearerAuthFilter;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.AnswerQuestionCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.ISimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.QuestionResult;
import com.unicauca.lisw2t2g08.simulacro.domain.Score;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroStatus;

/** Punto de entrada REST de Simulacros. Solo traduce HTTP <-> ISimulacroService. */
@RestController
@RequestMapping("/simulacros")
public class SimulacroController {

    public record GenerateRequest(String competence, String topic, String difficulty, Integer quantity) { }

    public record AnswerRequest(Integer option) { }

    /**
     * Pregunta tal como la ve el estudiante. Mientras el simulacro está en curso no incluye la
     * opción correcta ni la justificación; una vez calificado añade si acertó y cuál era la correcta.
     * Los campos nulos se omiten.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record QuestionView(String id, String name, String context, String statement, List<String> options,
                               String competence, String topic, String difficulty,
                               Integer selectedOption, Boolean correct, Integer correctOption) {
        static QuestionView of(ExamQuestion q, Integer selected, QuestionResult result) {
            return new QuestionView(q.id(), q.name(), q.context(), q.statement(), q.options(),
                    q.competence(), q.topic(), q.difficulty() == null ? null : q.difficulty().name(), selected,
                    result == null ? null : result.correct(), result == null ? null : result.correctOption());
        }
    }

    public record FilterView(String competence, String topic, String difficulty) { }

    private static FilterView filterView(Simulacro s) {
        return new FilterView(s.filter().competence(), s.filter().topic(),
                s.filter().difficulty() == null ? null : s.filter().difficulty().name());
    }

    public record ScoreView(int correct, int total, double percentage) {
        static ScoreView of(Score s) {
            return new ScoreView(s.correct(), s.total(), s.percentage());
        }
    }

    /** {@code remainingSeconds} es el tiempo que queda al momento de la respuesta; 0 si ya no corre. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SimulacroResponse(String id, String student, SimulacroStatus status, Instant createdAt,
                                    Instant deadline, long timeLimitSeconds, long remainingSeconds,
                                    int quantity, FilterView filter, List<QuestionView> questions,
                                    ScoreView score, Instant submittedAt) {
        static SimulacroResponse of(Simulacro s, Instant now) {
            Map<String, QuestionResult> results = s.results().stream()
                    .collect(Collectors.toMap(QuestionResult::questionId, r -> r));
            return new SimulacroResponse(s.id(), s.studentLogin(), s.status(), s.createdAt(), s.deadline(),
                    s.timeLimit().toSeconds(), s.remaining(now).toSeconds(), s.quantity(),
                    filterView(s),
                    s.questions().stream()
                            .map(q -> QuestionView.of(q, s.answers().get(q.id()), results.get(q.id()))).toList(),
                    s.score().map(ScoreView::of).orElse(null), s.submittedAt());
        }
    }

    /**
     * Fila del historial: lo justo para listar. No lleva las preguntas (para eso está el detalle,
     * {@code GET /simulacros/{id}}); el puntaje y la fecha de calificación solo existen si ya se calificó.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record HistoryItem(String id, SimulacroStatus status, Instant createdAt, FilterView filter, int quantity,
                              ScoreView score, Instant submittedAt) {
        static HistoryItem of(Simulacro s) {
            return new HistoryItem(s.id(), s.status(), s.createdAt(), filterView(s), s.quantity(),
                    s.score().map(ScoreView::of).orElse(null), s.submittedAt());
        }
    }

    private final ISimulacroService service;
    private final Clock clock;

    public SimulacroController(ISimulacroService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SimulacroResponse generate(@RequestBody GenerateRequest request,
                                      @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return view(service.generate(new GenerateSimulacroCommand(
                user, request.competence(), request.topic(), request.difficulty(), request.quantity())));
    }

    /** HU06.3: historial del estudiante autenticado, del más reciente al más antiguo. */
    @GetMapping
    public List<HistoryItem> history(@RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return service.history(user).stream().map(HistoryItem::of).toList();
    }

    @GetMapping("/{id}")
    public SimulacroResponse get(@PathVariable String id,
                                 @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return view(service.get(user, id));
    }

    @PutMapping("/{id}/respuestas/{questionId}")
    public SimulacroResponse answer(@PathVariable String id, @PathVariable String questionId,
                                    @RequestBody AnswerRequest request,
                                    @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return view(service.answer(new AnswerQuestionCommand(user, id, questionId, request.option())));
    }

    @PostMapping("/{id}/enviar")
    public SimulacroResponse submit(@PathVariable String id,
                                    @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return view(service.submit(user, id));
    }

    private SimulacroResponse view(Simulacro simulacro) {
        return SimulacroResponse.of(simulacro, clock.instant());
    }
}

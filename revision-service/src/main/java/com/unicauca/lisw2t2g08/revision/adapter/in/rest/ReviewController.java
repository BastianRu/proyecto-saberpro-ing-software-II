package com.unicauca.lisw2t2g08.revision.adapter.in.rest;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.unicauca.lisw2t2g08.revision.domain.Assignment;
import com.unicauca.lisw2t2g08.revision.domain.CriterionRating;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationCriterion;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationForm;
import com.unicauca.lisw2t2g08.revision.domain.Review;
import com.unicauca.lisw2t2g08.revision.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.revision.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.revision.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.revision.adapter.in.security.BearerAuthFilter;
import com.unicauca.lisw2t2g08.revision.application.ReviewService;

/** Punto de entrada REST de Revisión. Solo traduce HTTP <-> ReviewService. */
@RestController
@RequestMapping("/revisiones")
public class ReviewController {

    /** Valoración de un criterio tal como llega: {@code rating} es Integer para distinguir «falta» de 0. */
    public record CriterionRequest(EvaluationCriterion criterion, Integer rating, String observations) {
        CriterionRating toDomain() {
            if (rating == null) {
                throw new IllegalArgumentException("Falta la valoración del criterio " + criterion);
            }
            return new CriterionRating(criterion, rating, observations);
        }
    }

    public record VerdictRequest(ReviewDecision decision, String observations, List<CriterionRequest> evaluation) {
        EvaluationForm toEvaluation() {
            return evaluation == null ? null
                    : EvaluationForm.of(evaluation.stream().map(c -> c == null ? null : c.toDomain()).toList());
        }
    }

    public record AssignmentRequest(String reviewer) { }

    /** Un revisor asignado: a quién, quién lo asignó y cuándo. */
    public record AssignmentView(String reviewer, String assignedBy, Instant assignedAt) {
        static AssignmentView of(Assignment a) {
            return new AssignmentView(a.reviewer(), a.assignedBy(), a.assignedAt());
        }
    }

    /** Valoración de un criterio tal como sale; la observación se omite si no hay. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record CriterionView(EvaluationCriterion criterion, String label, int rating, String observations) {
        static CriterionView of(CriterionRating r) {
            return new CriterionView(r.criterion(), r.criterion().label(), r.rating(), r.observations());
        }
    }

    /** {@code evaluation} se omite si la revisión no tiene formato (no completada, o anterior al formato). */
    public record ReviewResponse(Long id, String questionId, String requestedBy, Instant requestedAt,
                                 ReviewStatus status, String reviewer, Instant startedAt,
                                 ReviewDecision decision, String observations, Instant completedAt,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) List<CriterionView> evaluation,
                                 List<AssignmentView> assignments) {
        static ReviewResponse of(Review r) {
            return new ReviewResponse(r.getId(), r.getQuestionId(), r.getRequestedBy(), r.getRequestedAt(),
                    r.getStatus(), r.getReviewer(), r.getStartedAt(), r.getDecision(), r.getObservations(),
                    r.getCompletedAt(), r.getEvaluation() == null ? null
                            : r.getEvaluation().ratings().stream().map(CriterionView::of).toList(),
                    r.getAssignments().stream().map(AssignmentView::of).toList());
        }
    }

    /** Qué debe valorar el revisor: la escala y los criterios del formato. */
    public record FormatView(int minRating, int maxRating, List<CriterionDescription> criteria) { }

    public record CriterionDescription(EvaluationCriterion criterion, String label) { }

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    /**
     * @param status        filtro opcional por estado.
     * @param assignedToMe  si es true, solo las revisiones en las que quien consulta está asignado (HU05.2).
     */
    @GetMapping
    public List<ReviewResponse> list(@RequestParam(required = false) ReviewStatus status,
                                     @RequestParam(required = false, defaultValue = "false") boolean assignedToMe,
                                     @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        List<Review> reviews = assignedToMe ? service.listAssignedTo(user.login(), status) : service.list(status);
        return reviews.stream().map(ReviewResponse::of).toList();
    }

    /** HU05.3: criterios y escala del formato de evaluación que hay que diligenciar para dictaminar. */
    @GetMapping("/formato")
    public FormatView format() {
        return new FormatView(CriterionRating.MIN, CriterionRating.MAX,
                Arrays.stream(EvaluationCriterion.values()).map(c -> new CriterionDescription(c, c.label())).toList());
    }

    @GetMapping("/{id}")
    public ReviewResponse get(@PathVariable long id) {
        return ReviewResponse.of(service.get(id));
    }

    @GetMapping("/preguntas/{questionId}")
    public List<ReviewResponse> historyOf(@PathVariable String questionId) {
        return service.historyOf(questionId).stream().map(ReviewResponse::of).toList();
    }

    /** HU05.2: solo el administrador asigna revisores; el cuerpo es {@code {"reviewer": "login"}}. */
    @PostMapping("/{id}/asignaciones")
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse assign(@PathVariable long id, @RequestBody AssignmentRequest request,
                                 @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return ReviewResponse.of(service.assign(id, request.reviewer(), user));
    }

    @PostMapping("/{id}/tomar")
    public ReviewResponse take(@PathVariable long id,
                               @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return ReviewResponse.of(service.take(id, user));
    }

    @PostMapping("/{id}/dictamen")
    public ReviewResponse submitVerdict(@PathVariable long id, @RequestBody VerdictRequest request,
                                        @RequestAttribute(BearerAuthFilter.USER_ATTRIBUTE) AuthenticatedUser user) {
        return ReviewResponse.of(service.submitVerdict(id, user, request.decision(), request.observations(),
                request.toEvaluation()));
    }
}

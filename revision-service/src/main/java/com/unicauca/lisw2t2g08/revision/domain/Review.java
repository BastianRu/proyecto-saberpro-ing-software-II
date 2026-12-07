package com.unicauca.lisw2t2g08.revision.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Revisión por pares de una pregunta. Concentra las reglas de negocio de HU05:
 * <ul>
 *   <li>un revisor no puede revisar una pregunta que él mismo envió (es revisión "por pares");</li>
 *   <li>una revisión pendiente puede tener varios revisores asignados (HU05.2); si los tiene, solo ellos
 *       pueden tomarla, y si no tiene ninguno la puede tomar cualquier revisor;</li>
 *   <li>solo se toma una revisión pendiente y solo el revisor que la tomó emite el dictamen;</li>
 *   <li>rechazar exige observaciones, para que el autor sepa qué corregir;</li>
 *   <li>no se aprueba ni se rechaza sin diligenciar el formato de evaluación completo (HU05.3), que
 *       queda guardado con la revisión.</li>
 * </ul>
 * Los métodos assertCan* validan sin modificar nada, para que el servicio pueda comprobar las reglas
 * ANTES de llamar al Banco y no deje la pregunta cambiada si la revisión no es válida.
 */
public class Review {

    private Long id;
    private final String questionId;
    private final String requestedBy;
    private final Instant requestedAt;
    private ReviewStatus status;
    private String reviewer;
    private Instant startedAt;
    private ReviewDecision decision;
    private String observations;
    private Instant completedAt;
    private EvaluationForm evaluation;
    private final List<Assignment> assignments = new ArrayList<>();

    /** Revisión recién creada, pendiente de que un revisor la tome. */
    public static Review pending(String questionId, String requestedBy, Instant requestedAt) {
        return new Review(null, questionId, requestedBy, requestedAt, ReviewStatus.PENDIENTE,
                null, null, null, null, null, null);
    }

    /**
     * Reconstruye una revisión ya persistida.
     *
     * @param evaluation formato diligenciado; null en revisiones pendientes o en curso y en las
     *                   completadas antes de que existiera el formato.
     */
    public Review(Long id, String questionId, String requestedBy, Instant requestedAt, ReviewStatus status,
                  String reviewer, Instant startedAt, ReviewDecision decision, String observations,
                  Instant completedAt, EvaluationForm evaluation) {
        this(id, questionId, requestedBy, requestedAt, status, reviewer, startedAt, decision, observations,
                completedAt, evaluation, List.of());
    }

    /** Igual que el anterior, con los revisores asignados que ya tenía la revisión. */
    public Review(Long id, String questionId, String requestedBy, Instant requestedAt, ReviewStatus status,
                  String reviewer, Instant startedAt, ReviewDecision decision, String observations,
                  Instant completedAt, EvaluationForm evaluation, List<Assignment> assignments) {
        if (questionId == null || questionId.isBlank()) {
            throw new IllegalArgumentException("El identificador de la pregunta es obligatorio");
        }
        if (requestedAt == null || status == null) {
            throw new IllegalArgumentException("La fecha de solicitud y el estado son obligatorios");
        }
        this.id = id;
        this.questionId = questionId;
        this.requestedBy = (requestedBy == null || requestedBy.isBlank()) ? "sistema" : requestedBy;
        this.requestedAt = requestedAt;
        this.status = status;
        this.reviewer = reviewer;
        this.startedAt = startedAt;
        this.decision = decision;
        this.observations = observations;
        this.completedAt = completedAt;
        this.evaluation = evaluation;
        this.assignments.addAll(assignments);
    }

    /**
     * Valida que {@code reviewerLogin} se pueda asignar, sin modificar nada.
     *
     * @throws InvalidReviewOperationException si no está pendiente o el revisor ya estaba asignado;
     *         IllegalArgumentException si falta el revisor o es quien envió la pregunta.
     */
    public void assertCanBeAssigned(String reviewerLogin) {
        if (reviewerLogin == null || reviewerLogin.isBlank()) {
            throw new IllegalArgumentException("El revisor a asignar es obligatorio");
        }
        if (status != ReviewStatus.PENDIENTE) {
            throw new InvalidReviewOperationException(
                    "Solo se pueden asignar revisores a una revisión pendiente (estado actual: " + status + ")");
        }
        if (requestedBy.equals(reviewerLogin)) {
            throw new IllegalArgumentException("No se puede asignar como revisor a quien envió la pregunta");
        }
        if (isAssignedTo(reviewerLogin)) {
            throw new InvalidReviewOperationException("El revisor " + reviewerLogin + " ya está asignado a esta revisión");
        }
    }

    /** Asigna un revisor y deja constancia de quién lo hizo y cuándo. */
    public void assign(String reviewerLogin, String assignedBy, Instant now) {
        assertCanBeAssigned(reviewerLogin);
        assignments.add(new Assignment(reviewerLogin, assignedBy, now));
    }

    public boolean isAssignedTo(String login) {
        return assignments.stream().anyMatch(a -> a.reviewer().equals(login));
    }

    /** @throws InvalidReviewOperationException si no está pendiente; ForbiddenOperationException si es el autor o la revisión está asignada a otros. */
    public void assertCanBeTakenBy(String login) {
        if (status != ReviewStatus.PENDIENTE) {
            throw new InvalidReviewOperationException(
                    "Solo se puede tomar una revisión pendiente (estado actual: " + status + ")");
        }
        if (requestedBy.equals(login)) {
            throw new ForbiddenOperationException("No se puede revisar una pregunta enviada por uno mismo");
        }
        if (!assignments.isEmpty() && !isAssignedTo(login)) {
            throw new ForbiddenOperationException("La revisión está asignada a otros revisores");
        }
    }

    public void take(String login, Instant now) {
        assertCanBeTakenBy(login);
        this.status = ReviewStatus.EN_CURSO;
        this.reviewer = login;
        this.startedAt = now;
    }

    /**
     * @throws InvalidReviewOperationException si no está en curso; ForbiddenOperationException si no es el
     *         revisor asignado; IllegalArgumentException si falta el dictamen, el formato de evaluación o la
     *         observación de un rechazo.
     */
    public void assertCanBeCompletedBy(String login, ReviewDecision decision, String observations,
                                       EvaluationForm evaluation) {
        if (status != ReviewStatus.EN_CURSO) {
            throw new InvalidReviewOperationException(
                    "Solo se puede emitir dictamen sobre una revisión en curso (estado actual: " + status + ")");
        }
        if (!login.equals(reviewer)) {
            throw new ForbiddenOperationException("Solo el revisor que tomó la revisión puede emitir el dictamen");
        }
        if (decision == null) {
            throw new IllegalArgumentException("El dictamen es obligatorio (APROBAR o RECHAZAR)");
        }
        if (evaluation == null) {
            throw new IllegalArgumentException(
                    "No se puede aprobar ni rechazar sin diligenciar el formato de evaluación");
        }
        if (decision == ReviewDecision.RECHAZAR && (observations == null || observations.isBlank())) {
            throw new IllegalArgumentException("Un rechazo debe incluir observaciones para el autor");
        }
    }

    public void complete(String login, ReviewDecision decision, String observations, EvaluationForm evaluation,
                         Instant now) {
        assertCanBeCompletedBy(login, decision, observations, evaluation);
        this.status = ReviewStatus.COMPLETADA;
        this.decision = decision;
        this.evaluation = evaluation;
        this.observations = (observations == null || observations.isBlank()) ? null : observations.trim();
        this.completedAt = now;
    }

    /** El autor retiró la pregunta (volvió a Borrador): la revisión pendiente ya no tiene objeto. */
    public void cancel(Instant now) {
        if (status != ReviewStatus.PENDIENTE) {
            throw new InvalidReviewOperationException("Solo se puede cancelar una revisión pendiente");
        }
        this.status = ReviewStatus.CANCELADA;
        this.completedAt = now;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getQuestionId() { return questionId; }
    public String getRequestedBy() { return requestedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public ReviewStatus getStatus() { return status; }
    public String getReviewer() { return reviewer; }
    public Instant getStartedAt() { return startedAt; }
    public ReviewDecision getDecision() { return decision; }
    public String getObservations() { return observations; }
    public Instant getCompletedAt() { return completedAt; }
    /** @return formato diligenciado, o null si la revisión no lo tiene (no completada, o anterior al formato). */
    public EvaluationForm getEvaluation() { return evaluation; }
    /** @return los revisores asignados, en el orden en que se asignaron; vacía si no hay ninguno. */
    public List<Assignment> getAssignments() { return Collections.unmodifiableList(assignments); }
}

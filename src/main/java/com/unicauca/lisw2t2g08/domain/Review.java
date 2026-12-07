package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;
import java.util.List;

/**
 * Revision por pares de una pregunta, como la entrega revision-service.
 *
 * <p>Los campos que dependen del avance (revisor, dictamen, fechas, formato) son {@code null}
 * mientras la revision no llega a ese punto. {@code assignments} son los revisores que el
 * administrador le asigno (vacia si no tiene ninguno: entonces la puede tomar cualquier revisor).
 */
public record Review(long id, String questionId, String requestedBy, Instant requestedAt, ReviewStatus status,
                     String reviewer, Instant startedAt, ReviewDecision decision, String observations,
                     Instant completedAt, List<CriterionRating> evaluation, List<Assignment> assignments) {

    public Review {
        evaluation = evaluation == null ? List.of() : List.copyOf(evaluation);
        assignments = assignments == null ? List.of() : List.copyOf(assignments);
    }

    /** @return {@code true} si {@code login} es uno de los revisores asignados. */
    public boolean isAssignedTo(String login) {
        return assignments.stream().anyMatch(a -> a.reviewer().equals(login));
    }
}

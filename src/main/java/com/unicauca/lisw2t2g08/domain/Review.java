package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;
import java.util.List;

/**
 * Revision por pares de una pregunta, como la entrega revision-service.
 *
 * <p>Los campos que dependen del avance (revisor, dictamen, fechas, formato) son {@code null}
 * mientras la revision no llega a ese punto.
 */
public record Review(long id, String questionId, String requestedBy, Instant requestedAt, ReviewStatus status,
                     String reviewer, Instant startedAt, ReviewDecision decision, String observations,
                     Instant completedAt, List<CriterionRating> evaluation) {

    public Review {
        evaluation = evaluation == null ? List.of() : List.copyOf(evaluation);
    }
}

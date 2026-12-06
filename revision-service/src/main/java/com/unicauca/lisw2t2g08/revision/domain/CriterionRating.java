package com.unicauca.lisw2t2g08.revision.domain;

/**
 * Valoración de un criterio: un puntaje de {@value #MIN} (deficiente) a {@value #MAX} (excelente) y
 * una observación opcional.
 *
 * @param criterion    criterio valorado.
 * @param rating       puntaje entre {@value #MIN} y {@value #MAX}.
 * @param observations comentario del revisor sobre este criterio; null si no escribió ninguno.
 */
public record CriterionRating(EvaluationCriterion criterion, int rating, String observations) {

    public static final int MIN = 1;
    public static final int MAX = 5;

    public CriterionRating {
        if (criterion == null) {
            throw new IllegalArgumentException("Falta el criterio que se valora");
        }
        if (rating < MIN || rating > MAX) {
            throw new IllegalArgumentException("La valoración de " + criterion + " debe estar entre " + MIN
                    + " y " + MAX + " (recibido: " + rating + ")");
        }
        observations = (observations == null || observations.isBlank()) ? null : observations.trim();
    }
}

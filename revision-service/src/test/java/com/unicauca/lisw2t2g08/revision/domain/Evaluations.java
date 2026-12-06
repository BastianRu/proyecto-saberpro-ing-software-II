package com.unicauca.lisw2t2g08.revision.domain;

import java.util.Arrays;

/** Fábrica de formatos de evaluación para las pruebas de todas las capas. */
public final class Evaluations {

    /** Formato completo en JSON, tal como lo envía un cliente (todos los criterios con 4). */
    public static final String JSON = "[{\"criterion\":\"CLARIDAD\",\"rating\":4},"
            + "{\"criterion\":\"DISTRACTORES\",\"rating\":4},"
            + "{\"criterion\":\"COHERENCIA\",\"rating\":4},"
            + "{\"criterion\":\"CORRECCION_CONCEPTUAL\",\"rating\":4}]";

    private Evaluations() {
    }

    /** @return formato completo con la misma valoración en todos los criterios y sin observaciones. */
    public static EvaluationForm uniform(int rating) {
        return EvaluationForm.of(Arrays.stream(EvaluationCriterion.values())
                .map(c -> new CriterionRating(c, rating, null)).toList());
    }

    /** @return formato completo con 4 en todos los criterios. */
    public static EvaluationForm complete() {
        return uniform(4);
    }
}

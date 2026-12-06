package com.unicauca.lisw2t2g08.revision.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Formato de evaluación diligenciado: una valoración por cada {@link EvaluationCriterion}, sin
 * faltar ninguno ni repetirse. Es inmutable y siempre completo: la validación está en el
 * constructor, así que un formato incompleto no se puede construir y nada que reciba un
 * {@code EvaluationForm} tiene que volver a comprobarlo.
 *
 * @param ratings valoraciones; quedan en el orden de los criterios.
 * @throws IllegalArgumentException (al construir) si no hay valoraciones, si falta algún criterio o si alguno se repite.
 */
public record EvaluationForm(List<CriterionRating> ratings) {

    public EvaluationForm {
        if (ratings == null || ratings.isEmpty()) {
            throw new IllegalArgumentException("Falta diligenciar el formato de evaluación: valore "
                    + names(EnumSet.allOf(EvaluationCriterion.class)));
        }
        Set<EvaluationCriterion> seen = EnumSet.noneOf(EvaluationCriterion.class);
        for (CriterionRating rating : ratings) {
            if (rating == null) {
                throw new IllegalArgumentException("El formato de evaluación tiene una valoración vacía");
            }
            if (!seen.add(rating.criterion())) {
                throw new IllegalArgumentException("El criterio " + rating.criterion() + " está repetido en el formato");
            }
        }
        Set<EvaluationCriterion> missing = EnumSet.complementOf(EnumSet.copyOf(seen));
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("El formato de evaluación está incompleto; falta valorar: " + names(missing));
        }
        ratings = ratings.stream().sorted(Comparator.comparing(CriterionRating::criterion)).toList();
    }

    /** Atajo para construir desde cualquier colección; aplica las mismas validaciones. */
    public static EvaluationForm of(Collection<CriterionRating> ratings) {
        // ArrayList y no List.copyOf: este lanzaría NullPointerException ante un elemento nulo
        // antes de que el constructor pueda explicar el problema
        return new EvaluationForm(ratings == null ? null : new ArrayList<>(ratings));
    }

    /** @return la valoración del criterio dado (siempre existe: el formato está completo). */
    public CriterionRating ratingOf(EvaluationCriterion criterion) {
        return ratings.stream().filter(r -> r.criterion() == criterion).findFirst().orElseThrow();
    }

    private static String names(Set<EvaluationCriterion> criteria) {
        return criteria.stream().map(Enum::name).collect(Collectors.joining(", "));
    }
}

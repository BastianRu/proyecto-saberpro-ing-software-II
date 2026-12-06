package com.unicauca.lisw2t2g08.simulacro.domain;

import java.util.List;

/**
 * Resultado de un {@link ResultBreakdown}: el desempeño por grupo y los dos extremos destacados.
 *
 * @param dimension   por qué se agrupó (por ejemplo {@code "competencia"}).
 * @param minAnswered mínimo de respondidas con que se evaluó cada grupo.
 * @param groups      desempeño de cada grupo, en orden alfabético.
 * @param strongest   grupo evaluado con mejor porcentaje, o null si no hay con qué contrastar.
 * @param weakest     grupo evaluado con peor porcentaje, o null si no hay con qué contrastar.
 */
public record Breakdown(String dimension, int minAnswered, List<GroupPerformance> groups,
                        GroupPerformance strongest, GroupPerformance weakest) {
}

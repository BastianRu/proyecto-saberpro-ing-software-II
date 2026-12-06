package com.unicauca.lisw2t2g08.domain;

import java.util.List;

/**
 * Formato de evaluacion que el revisor debe diligenciar (HU05.3): la escala y los criterios.
 * Lo publica revision-service, de modo que el cliente arma el formulario con lo que el servicio
 * exige y no con una copia de los criterios.
 *
 * @param minRating valoracion minima de la escala.
 * @param maxRating valoracion maxima de la escala.
 * @param criteria  criterios en el orden en que se presentan.
 */
public record ReviewFormat(int minRating, int maxRating, List<Criterion> criteria) {

    /** Un criterio del formato: su codigo (se envia al servicio) y su descripcion (se muestra). */
    public record Criterion(String code, String label) { }

    public ReviewFormat {
        criteria = List.copyOf(criteria);
    }
}

package com.unicauca.lisw2t2g08.domain;

/**
 * Valoracion de un criterio dentro de un formato de evaluacion diligenciado.
 *
 * @param criterion    codigo del criterio.
 * @param label        descripcion del criterio (vacia al enviar; el servicio la devuelve al leer).
 * @param rating       puntaje dentro de la escala del formato.
 * @param observations comentario opcional del revisor; puede ser null.
 */
public record CriterionRating(String criterion, String label, int rating, String observations) {

    /** Valoracion lista para enviar: el servicio ya conoce la descripcion del criterio. */
    public static CriterionRating of(String criterion, int rating, String observations) {
        return new CriterionRating(criterion, "", rating, observations);
    }
}

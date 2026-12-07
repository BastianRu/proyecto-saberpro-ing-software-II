package com.unicauca.lisw2t2g08.service;

import java.util.List;

import com.unicauca.lisw2t2g08.domain.CriterionRating;
import com.unicauca.lisw2t2g08.domain.Review;
import com.unicauca.lisw2t2g08.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.domain.ReviewFormat;
import com.unicauca.lisw2t2g08.domain.ReviewStatus;

/**
 * Abstraccion de la revision por pares para la capa de presentacion (HU05). La implementacion
 * vigente ({@code RestReviewClient}) la delega en revision-service, que aplica las reglas: quien
 * puede revisar, que no se revise la propia pregunta y que el formato sea completo.
 *
 * <p>Todas las operaciones pueden lanzar {@link IllegalStateException} con el mensaje del servicio
 * si la operacion se rechaza (por ejemplo, una revision ya tomada por otra persona).
 */
public interface IReviewService {

    /**
     * @param status filtro por estado; {@code null} trae todas.
     * @return revisiones que cumplen el filtro.
     */
    List<Review> list(ReviewStatus status);

    /**
     * HU05.2: cada revisor ve las revisiones que tiene asignadas.
     *
     * @param status filtro por estado; {@code null} trae todas.
     * @return las revisiones en las que el usuario autenticado esta asignado.
     */
    List<Review> listAssignedToMe(ReviewStatus status);

    /**
     * HU05.2: el administrador asigna un revisor a una revision pendiente. El servicio comprueba que
     * quien asigna sea administrador, que el asignado exista, este activo y sea REVISOR, y que no sea
     * quien envio la pregunta.
     *
     * @param reviewId      identificador de la revision.
     * @param reviewerLogin login del revisor a asignar.
     * @return la revision con sus asignaciones actualizadas.
     */
    Review assign(long reviewId, String reviewerLogin);

    /** @return criterios y escala del formato de evaluacion que hay que diligenciar para dictaminar. */
    ReviewFormat format();

    /**
     * El revisor autenticado toma una revision pendiente; el servicio avanza la pregunta a En revision.
     *
     * @param reviewId identificador de la revision.
     * @return la revision actualizada.
     */
    Review take(long reviewId);

    /**
     * Emite el dictamen de una revision que el revisor autenticado tomo.
     *
     * @param reviewId     identificador de la revision.
     * @param decision     aprobar o rechazar.
     * @param observations obligatorias si se rechaza.
     * @param evaluation   una valoracion por cada criterio del {@link #format()}.
     * @return la revision completada.
     */
    Review submitVerdict(long reviewId, ReviewDecision decision, String observations,
                         List<CriterionRating> evaluation);

    /**
     * @param questionId identificador de la pregunta.
     * @return historial de revisiones de la pregunta, con su formato de evaluacion si lo hay.
     */
    List<Review> historyOf(String questionId);
}

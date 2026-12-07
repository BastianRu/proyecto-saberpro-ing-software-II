package com.unicauca.lisw2t2g08.revision.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class ReviewTest {

    private static final Instant T0 = Instant.parse("2026-11-19T10:00:00Z");

    private static Review pending() {
        return Review.pending("P-001", "ana", T0);
    }

    private static Review inProgress() {
        Review review = pending();
        review.take("beto", T0);
        return review;
    }

    @Test
    void unaRevisionNuevaEstaPendiente() {
        assertEquals(ReviewStatus.PENDIENTE, pending().getStatus());
    }

    @Test
    void unRevisorNoPuedeRevisarSuPropiaPregunta() {
        assertThrows(ForbiddenOperationException.class, () -> pending().take("ana", T0));
    }

    @Test
    void tomarRegistraAlRevisorYPasaAEnCurso() {
        Review review = inProgress();
        assertEquals(ReviewStatus.EN_CURSO, review.getStatus());
        assertEquals("beto", review.getReviewer());
    }

    @Test
    void noSePuedeTomarDosVeces() {
        assertThrows(InvalidReviewOperationException.class, () -> inProgress().take("carla", T0));
    }

    @Test
    void aprobarCompletaLaRevisionSinExigirObservaciones() {
        Review review = inProgress();
        review.complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0);
        assertEquals(ReviewStatus.COMPLETADA, review.getStatus());
        assertEquals(ReviewDecision.APROBAR, review.getDecision());
    }

    @Test
    void rechazarExigeObservaciones() {
        assertThrows(IllegalArgumentException.class,
                () -> inProgress().complete("beto", ReviewDecision.RECHAZAR, "  ", Evaluations.complete(), T0));
        Review review = inProgress();
        review.complete("beto", ReviewDecision.RECHAZAR, " Falta la justificación ", Evaluations.complete(), T0);
        assertEquals("Falta la justificación", review.getObservations());
    }

    @Test
    void soloElRevisorAsignadoEmiteElDictamen() {
        assertThrows(ForbiddenOperationException.class,
                () -> inProgress().complete("carla", ReviewDecision.APROBAR, null, Evaluations.complete(), T0));
    }

    @Test
    void noSeEmiteDictamenSobreUnaRevisionPendienteOCompletada() {
        assertThrows(InvalidReviewOperationException.class,
                () -> pending().complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0));
        Review done = inProgress();
        done.complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0);
        assertThrows(InvalidReviewOperationException.class,
                () -> done.complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0));
    }

    @Test
    void sinDictamenEsArgumentoInvalido() {
        assertThrows(IllegalArgumentException.class, () -> inProgress().complete("beto", null, null, Evaluations.complete(), T0));
    }

    @Test
    void soloSeCancelaUnaRevisionPendiente() {
        Review review = pending();
        review.cancel(T0);
        assertEquals(ReviewStatus.CANCELADA, review.getStatus());
        assertThrows(InvalidReviewOperationException.class, () -> inProgress().cancel(T0));
    }

    @Test
    void cadaDictamenApuntaAlEstadoCorrectoDelBanco() {
        assertEquals("APROBADA", ReviewDecision.APROBAR.targetQuestionState());
        assertEquals("RECHAZADA", ReviewDecision.RECHAZAR.targetQuestionState());
    }

    // ---- HU05.3: formato de evaluación

    @Test
    void noSeApruebaNiSeRechazaSinDiligenciarElFormato() {
        assertThrows(IllegalArgumentException.class,
                () -> inProgress().complete("beto", ReviewDecision.APROBAR, null, null, T0));
        assertThrows(IllegalArgumentException.class,
                () -> inProgress().complete("beto", ReviewDecision.RECHAZAR, "Falta contexto", null, T0));
    }

    @Test
    void unIntentoSinFormatoNoCambiaLaRevision() {
        Review review = inProgress();

        assertThrows(IllegalArgumentException.class,
                () -> review.complete("beto", ReviewDecision.APROBAR, null, null, T0));

        assertEquals(ReviewStatus.EN_CURSO, review.getStatus());
        assertNull(review.getDecision());
        assertNull(review.getEvaluation());
    }

    @Test
    void elFormatoDiligenciadoQuedaEnLaRevisionCompletada() {
        Review review = inProgress();
        EvaluationForm form = Evaluations.uniform(2);

        review.complete("beto", ReviewDecision.RECHAZAR, "Distractores débiles", form, T0);

        assertEquals(form, review.getEvaluation());
    }

    @Test
    void rechazarSigueExigiendoObservacionesAunqueElFormatoEsteCompleto() {
        assertThrows(IllegalArgumentException.class,
                () -> inProgress().complete("beto", ReviewDecision.RECHAZAR, null, Evaluations.uniform(1), T0));
    }

    @Test
    void unaRevisionSinCompletarNoTieneFormato() {
        assertNull(pending().getEvaluation());
        assertNull(inProgress().getEvaluation());
    }

    // ---- HU05.2: asignar revisores

    @Test
    void unaRevisionNuevaNoTieneRevisoresAsignados() {
        assertEquals(java.util.List.of(), pending().getAssignments());
    }

    @Test
    void seAsignaVariosRevisoresConQuienLosAsignoYCuando() {
        Review review = pending();

        review.assign("beto", "admin", T0);
        review.assign("carla", "admin", T0.plusSeconds(5));

        assertEquals(java.util.List.of("beto", "carla"),
                review.getAssignments().stream().map(Assignment::reviewer).toList());
        assertEquals(new Assignment("carla", "admin", T0.plusSeconds(5)), review.getAssignments().get(1));
    }

    @Test
    void noSeAsignaComoRevisorAQuienEnvioLaPregunta() {
        assertThrows(IllegalArgumentException.class, () -> pending().assign("ana", "admin", T0));
    }

    @Test
    void noSeAsignaDosVecesAlMismoRevisor() {
        Review review = pending();
        review.assign("beto", "admin", T0);

        assertThrows(InvalidReviewOperationException.class, () -> review.assign("beto", "admin", T0));
    }

    @Test
    void soloSeAsignaEnUnaRevisionPendiente() {
        assertThrows(InvalidReviewOperationException.class, () -> inProgress().assign("carla", "admin", T0));
    }

    @Test
    void sinRevisorEnBlancoNiNulo() {
        assertThrows(IllegalArgumentException.class, () -> pending().assign(" ", "admin", T0));
        assertThrows(IllegalArgumentException.class, () -> pending().assign(null, "admin", T0));
    }

    @Test
    void conRevisoresAsignadosSoloEllosPuedenTomarla() {
        Review review = pending();
        review.assign("beto", "admin", T0);

        assertThrows(ForbiddenOperationException.class, () -> review.take("carla", T0));
        review.take("beto", T0);

        assertEquals("beto", review.getReviewer());
    }

    @Test
    void conVariosAsignadosCualquieraDeEllosPuedeTomarla() {
        Review review = pending();
        review.assign("beto", "admin", T0);
        review.assign("carla", "admin", T0);

        review.take("carla", T0);

        assertEquals("carla", review.getReviewer());
    }

    @Test
    void sinAsignadosLaPuedeTomarCualquierRevisor() {
        Review review = pending();

        review.take("carla", T0);

        assertEquals("carla", review.getReviewer());
    }
}

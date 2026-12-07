package com.unicauca.lisw2t2g08.revision.adapter.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.revision.config.ReviewConfig;
import com.unicauca.lisw2t2g08.revision.domain.CriterionRating;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationCriterion;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationForm;
import com.unicauca.lisw2t2g08.revision.domain.Evaluations;
import com.unicauca.lisw2t2g08.revision.domain.Review;
import com.unicauca.lisw2t2g08.revision.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.revision.domain.ReviewStatus;

/** Persistencia del formato de evaluación (HU05.3) contra SQLite en memoria con el esquema real. */
class SQLiteReviewRepositoryTest {

    private static final Instant T0 = Instant.parse("2026-12-06T10:00:00Z");

    private Connection connection;
    private SQLiteReviewRepository repository;

    @BeforeEach
    void setUp() throws Exception {
        connection = new ReviewConfig().connection("jdbc:sqlite::memory:");
        repository = new SQLiteReviewRepository(connection);
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    private Review inProgress(String eventId, String question) {
        Review review = Review.pending(question, "ana", T0);
        repository.createFromEvent(eventId, review);
        review.take("beto", T0);
        repository.update(review);
        return review;
    }

    @Test
    void elFormatoCompletoSeGuardaYSeRecuperaConCadaValoracionYObservacion() {
        Review review = inProgress("e1", "P-001");
        EvaluationForm form = EvaluationForm.of(java.util.List.of(
                new CriterionRating(EvaluationCriterion.CLARIDAD, 2, "Ambigua"),
                new CriterionRating(EvaluationCriterion.DISTRACTORES, 5, null),
                new CriterionRating(EvaluationCriterion.COHERENCIA, 3, "El contexto no se usa"),
                new CriterionRating(EvaluationCriterion.CORRECCION_CONCEPTUAL, 1, null)));
        review.complete("beto", ReviewDecision.RECHAZAR, "Reformular", form, T0);

        repository.update(review);

        Review loaded = repository.findById(review.getId()).orElseThrow();
        assertEquals(ReviewStatus.COMPLETADA, loaded.getStatus());
        assertEquals(form, loaded.getEvaluation());
        assertEquals("El contexto no se usa", loaded.getEvaluation().ratingOf(EvaluationCriterion.COHERENCIA).observations());
        assertNull(loaded.getEvaluation().ratingOf(EvaluationCriterion.DISTRACTORES).observations());
    }

    @Test
    void elFormatoSaleEnLasConsultasPorPreguntaYPorEstado() {
        Review review = inProgress("e1", "P-001");
        review.complete("beto", ReviewDecision.APROBAR, null, Evaluations.uniform(4), T0);
        repository.update(review);

        assertEquals(Evaluations.uniform(4), repository.findByQuestionId("P-001").get(0).getEvaluation());
        assertEquals(Evaluations.uniform(4), repository.findByStatus(ReviewStatus.COMPLETADA).get(0).getEvaluation());
    }

    @Test
    void unaRevisionSinCompletarNoTieneFormato() {
        Review review = inProgress("e1", "P-001");

        assertNull(repository.findById(review.getId()).orElseThrow().getEvaluation());
    }

    @Test
    void unaRevisionCompletadaAntesDelFormatoSigueLeyendose() throws Exception {
        // Una revisión de la iteración anterior: COMPLETADA, con dictamen, y sin filas de formato
        Review review = inProgress("e1", "P-001");
        try (Statement st = connection.createStatement()) {
            st.execute("UPDATE reviews SET status = 'COMPLETADA', decision = 'APROBAR', completed_at = '"
                    + T0 + "' WHERE id = " + review.getId());
        }

        Review loaded = repository.findById(review.getId()).orElseThrow();

        assertEquals(ReviewStatus.COMPLETADA, loaded.getStatus());
        assertNull(loaded.getEvaluation());
    }

    @Test
    void actualizarVariasVecesNoDuplicaLasFilasDelFormato() throws Exception {
        Review review = inProgress("e1", "P-001");
        review.complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0);
        repository.update(review);
        repository.update(review);

        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM review_evaluations")) {
            rs.next();
            assertEquals(EvaluationCriterion.values().length, rs.getInt(1));
        }
    }

    @Test
    void siFallaGuardarElFormatoLaRevisionNoQuedaCompletada() throws Exception {
        Review review = inProgress("e1", "P-001");
        review.complete("beto", ReviewDecision.APROBAR, null, Evaluations.complete(), T0);
        try (Statement st = connection.createStatement()) {
            st.execute("DROP TABLE review_evaluations"); // fuerza el fallo al guardar el formato
        }

        assertThrows(RuntimeException.class, () -> repository.update(review));

        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT status FROM reviews WHERE id = " + review.getId())) {
            rs.next();
            assertEquals("EN_CURSO", rs.getString(1), "la transacción debe revertir el cambio de estado");
        }
    }

    // ---- HU05.2: asignaciones

    @Test
    void lasAsignacionesSeGuardanYSeRecuperanConQuienYCuando() {
        Review review = Review.pending("P-010", "ana", T0);
        repository.createFromEvent("a1", review);
        review.assign("beto", "admin", T0.plusSeconds(1));
        review.assign("carla", "admin", T0.plusSeconds(2));

        repository.update(review);

        Review loaded = repository.findById(review.getId()).orElseThrow();
        assertEquals(review.getAssignments(), loaded.getAssignments());
        assertEquals("admin", loaded.getAssignments().get(0).assignedBy());
    }

    @Test
    void guardarDeNuevoNoDuplicaNiCambiaLasAsignacionesYaGuardadas() {
        Review review = Review.pending("P-011", "ana", T0);
        repository.createFromEvent("a2", review);
        review.assign("beto", "admin", T0);
        repository.update(review);

        repository.update(review);
        repository.update(review);

        assertEquals(1, repository.findById(review.getId()).orElseThrow().getAssignments().size());
    }

    @Test
    void sePuedeBuscarPorRevisorAsignadoYFiltrarPorEstado() {
        Review r1 = Review.pending("P-012", "ana", T0);
        Review r2 = Review.pending("P-013", "ana", T0.plusSeconds(1));
        Review r3 = Review.pending("P-014", "ana", T0.plusSeconds(2));
        repository.createFromEvent("a3", r1);
        repository.createFromEvent("a4", r2);
        repository.createFromEvent("a5", r3);
        r1.assign("beto", "admin", T0);
        r2.assign("beto", "admin", T0);
        r3.assign("carla", "admin", T0);
        r2.take("beto", T0);
        repository.update(r1);
        repository.update(r2);
        repository.update(r3);

        assertEquals(java.util.List.of("P-012", "P-013"),
                repository.findByAssignee("beto", null).stream().map(Review::getQuestionId).toList());
        assertEquals(java.util.List.of("P-012"),
                repository.findByAssignee("beto", ReviewStatus.PENDIENTE).stream().map(Review::getQuestionId).toList());
        assertEquals(java.util.List.of(), repository.findByAssignee("nadie", null));
    }
}

package com.unicauca.lisw2t2g08.revision.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.revision.adapter.out.persistence.SQLiteReviewRepository;
import com.unicauca.lisw2t2g08.revision.config.ReviewConfig;
import com.unicauca.lisw2t2g08.revision.domain.CriterionRating;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationCriterion;
import com.unicauca.lisw2t2g08.revision.domain.EvaluationForm;
import com.unicauca.lisw2t2g08.revision.domain.Evaluations;
import com.unicauca.lisw2t2g08.revision.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.revision.domain.InvalidReviewOperationException;
import com.unicauca.lisw2t2g08.revision.domain.Review;
import com.unicauca.lisw2t2g08.revision.domain.ReviewDecision;
import com.unicauca.lisw2t2g08.revision.domain.ReviewStatus;
import com.unicauca.lisw2t2g08.revision.application.port.in.QuestionStateMessage;
import com.unicauca.lisw2t2g08.revision.application.security.AuthenticatedUser;

/** SQLite real en memoria (la idempotencia depende de la base) y el Banco reemplazado por un doble. */
class ReviewServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-19T15:00:00Z");

    private Connection connection;
    private FakeBancoClient banco;
    private FakeUserDirectory users;
    private ReviewService service;

    private final AuthenticatedUser beto = new AuthenticatedUser("beto", "REVISOR", "token-beto");
    private final AuthenticatedUser ana = new AuthenticatedUser("ana", "REVISOR", "token-ana");
    private final AuthenticatedUser carla = new AuthenticatedUser("carla", "REVISOR", "token-carla");
    private final AuthenticatedUser docente = new AuthenticatedUser("doc", "DOCENTE", "token-doc");
    private final AuthenticatedUser admin = new AuthenticatedUser("admin", "ADMINISTRADOR", "token-admin");

    @BeforeEach
    void setUp() throws Exception {
        connection = new ReviewConfig().connection("jdbc:sqlite::memory:");
        banco = new FakeBancoClient();
        users = new FakeUserDirectory().add("beto", "REVISOR", true).add("ana", "REVISOR", true)
                .add("carla", "REVISOR", true).add("doc", "DOCENTE", true).add("dormido", "REVISOR", false);
        service = new ReviewService(new SQLiteReviewRepository(connection), banco, users,
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    private static QuestionStateMessage event(String id, String question, String from, String to, String user) {
        return new QuestionStateMessage(id, question, from, to, user, NOW);
    }

    private Review submitted(String question) {
        service.onQuestionStateChanged(event("ev-" + question, question, "BORRADOR", "PENDIENTE_REVISION", "ana"));
        return service.historyOf(question).get(0);
    }

    @Test
    void unaPreguntaEnviadaARevisionCreaUnaRevisionPendiente() {
        Review review = submitted("P-001");

        assertEquals(ReviewStatus.PENDIENTE, review.getStatus());
        assertEquals("ana", review.getRequestedBy());
    }

    @Test
    void elMismoEventoEntregadoDosVecesCreaUnaSolaRevision() {
        QuestionStateMessage e = event("dup", "P-001", "BORRADOR", "PENDIENTE_REVISION", "ana");
        service.onQuestionStateChanged(e);
        service.onQuestionStateChanged(e);

        assertEquals(1, service.list(null).size());
    }

    @Test
    void otrosCambiosDeEstadoSeIgnoran() {
        service.onQuestionStateChanged(event("e1", "P-001", "PENDIENTE_REVISION", "EN_REVISION", "beto"));
        service.onQuestionStateChanged(event("e2", "P-001", "EN_REVISION", "APROBADA", "beto"));
        assertTrue(service.list(null).isEmpty());
    }

    @Test
    void siElAutorRetiraLaPreguntaSeCancelaLaRevisionPendiente() {
        submitted("P-001");

        service.onQuestionStateChanged(event("e2", "P-001", "PENDIENTE_REVISION", "BORRADOR", "ana"));

        assertEquals(ReviewStatus.CANCELADA, service.historyOf("P-001").get(0).getStatus());
    }

    @Test
    void tomarPideAlBancoEnRevisionConElTokenDelRevisorYLaDejaEnCurso() {
        Review review = submitted("P-001");

        Review taken = service.take(review.getId(), beto);

        assertEquals(ReviewStatus.EN_CURSO, taken.getStatus());
        assertEquals(new FakeBancoClient.Call("P-001", "EN_REVISION", "token-beto"), banco.calls.get(0));
        assertEquals(ReviewStatus.EN_CURSO, service.get(review.getId()).getStatus()); // persistido
    }

    @Test
    void quienNoEsRevisorNoPuedeTomar() {
        Review review = submitted("P-001");
        assertThrows(ForbiddenOperationException.class, () -> service.take(review.getId(), docente));
        assertTrue(banco.calls.isEmpty());
    }

    @Test
    void elAutorNoPuedeTomarSuPropiaPreguntaYElBancoNoSeEntera() {
        Review review = submitted("P-001");
        assertThrows(ForbiddenOperationException.class, () -> service.take(review.getId(), ana));
        assertTrue(banco.calls.isEmpty());
    }

    @Test
    void siElBancoRechazaLaRevisionSigueEnPendiente() {
        Review review = submitted("P-001");
        banco.failWith = new BancoRejectedException("Transicion no permitida de Borrador a En revisión");

        assertThrows(BancoRejectedException.class, () -> service.take(review.getId(), beto));

        assertEquals(ReviewStatus.PENDIENTE, service.get(review.getId()).getStatus());
    }

    @Test
    void siElBancoEstaCaidoLaRevisionSigueEnPendiente() {
        Review review = submitted("P-001");
        banco.failWith = new BancoUnavailableException("caído", null);

        assertThrows(BancoUnavailableException.class, () -> service.take(review.getId(), beto));

        assertEquals(ReviewStatus.PENDIENTE, service.get(review.getId()).getStatus());
    }

    @Test
    void aprobarPideAprobadaAlBancoYCompleta() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);

        Review done = service.submitVerdict(review.getId(), beto, ReviewDecision.APROBAR, null, Evaluations.complete());

        assertEquals(ReviewStatus.COMPLETADA, done.getStatus());
        assertEquals("APROBADA", banco.calls.get(1).targetState());
    }

    @Test
    void rechazarSinObservacionesNoLlegaAlBanco() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);
        banco.calls.clear();

        assertThrows(IllegalArgumentException.class,
                () -> service.submitVerdict(review.getId(), beto, ReviewDecision.RECHAZAR, "", Evaluations.complete()));

        assertTrue(banco.calls.isEmpty());
        assertEquals(ReviewStatus.EN_CURSO, service.get(review.getId()).getStatus());
    }

    @Test
    void otroRevisorNoPuedeEmitirElDictamen() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);
        AuthenticatedUser carla = new AuthenticatedUser("carla", "REVISOR", "t");

        assertThrows(ForbiddenOperationException.class,
                () -> service.submitVerdict(review.getId(), carla, ReviewDecision.APROBAR, null, Evaluations.complete()));
    }

    @Test
    void noSeEmiteDictamenSobreUnaRevisionPendiente() {
        Review review = submitted("P-001");
        assertThrows(InvalidReviewOperationException.class,
                () -> service.submitVerdict(review.getId(), beto, ReviewDecision.APROBAR, null, Evaluations.complete()));
    }

    @Test
    void filtraPorEstado() {
        Review first = submitted("P-001");
        submitted("P-002");
        service.take(first.getId(), beto);

        assertEquals(1, service.list(ReviewStatus.PENDIENTE).size());
        assertEquals(1, service.list(ReviewStatus.EN_CURSO).size());
        assertEquals(2, service.list(null).size());
    }

    // ---- HU05.3: formato de evaluación

    @Test
    void sinFormatoNoSeApruebaNiSeRechazaYElBancoNoSeEntera() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);
        banco.calls.clear();

        assertThrows(IllegalArgumentException.class,
                () -> service.submitVerdict(review.getId(), beto, ReviewDecision.APROBAR, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.submitVerdict(review.getId(), beto, ReviewDecision.RECHAZAR, "Mal", null));

        assertTrue(banco.calls.isEmpty(), "sin formato la pregunta no debe cambiar de estado en el Banco");
        assertEquals(ReviewStatus.EN_CURSO, service.get(review.getId()).getStatus());
    }

    @Test
    void elFormatoQuedaEnElHistorialDeRevisionesDeLaPregunta() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);
        EvaluationForm form = EvaluationForm.of(java.util.Arrays.stream(EvaluationCriterion.values())
                .map(c -> new CriterionRating(c, c.ordinal() + 1, c == EvaluationCriterion.CLARIDAD ? "Ambigua" : null))
                .toList());

        service.submitVerdict(review.getId(), beto, ReviewDecision.RECHAZAR, "Reformular el enunciado", form);

        Review fromHistory = service.historyOf("P-001").get(0);
        assertEquals(form, fromHistory.getEvaluation());
        assertEquals("Ambigua", fromHistory.getEvaluation().ratingOf(EvaluationCriterion.CLARIDAD).observations());
        assertEquals(4, fromHistory.getEvaluation().ratingOf(EvaluationCriterion.CORRECCION_CONCEPTUAL).rating());
    }

    @Test
    void siElBancoRechazaElDictamenElFormatoNoQuedaGuardado() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);
        banco.failWith = new BancoRejectedException("Transición no permitida");

        assertThrows(BancoRejectedException.class,
                () -> service.submitVerdict(review.getId(), beto, ReviewDecision.APROBAR, null, Evaluations.complete()));

        assertEquals(ReviewStatus.EN_CURSO, service.get(review.getId()).getStatus());
        assertNull(service.get(review.getId()).getEvaluation());
    }

    @Test
    void alAprobarSinObservacionesElFormatoBasta() {
        Review review = submitted("P-001");
        service.take(review.getId(), beto);

        Review done = service.submitVerdict(review.getId(), beto, ReviewDecision.APROBAR, null, Evaluations.uniform(5));

        assertEquals(ReviewStatus.COMPLETADA, done.getStatus());
        assertEquals(Evaluations.uniform(5), service.get(review.getId()).getEvaluation());
    }

    // ---- HU05.2: asignar revisores

    @Test
    void elAdministradorAsignaUnRevisorYQuedaQuienLoAsignoYCuando() {
        Review review = submitted("P-300");

        Review assigned = service.assign(review.getId(), "beto", admin);

        assertEquals(1, assigned.getAssignments().size());
        assertEquals("beto", assigned.getAssignments().get(0).reviewer());
        assertEquals("admin", assigned.getAssignments().get(0).assignedBy());
        assertEquals(NOW, assigned.getAssignments().get(0).assignedAt());
        assertEquals(assigned.getAssignments(), service.get(review.getId()).getAssignments(), "debe quedar guardado");
    }

    @Test
    void unaRevisionPuedeTenerMasDeUnRevisorAsignado() {
        Review review = submitted("P-301");

        service.assign(review.getId(), "beto", admin);
        service.assign(review.getId(), "carla", admin);

        assertEquals(2, service.get(review.getId()).getAssignments().size());
    }

    @Test
    void soloElAdministradorAsigna() {
        Review review = submitted("P-302");

        for (AuthenticatedUser user : new AuthenticatedUser[] {beto, ana, docente}) {
            assertThrows(ForbiddenOperationException.class, () -> service.assign(review.getId(), "carla", user),
                    user.role());
        }
        assertEquals(0, service.get(review.getId()).getAssignments().size());
    }

    @Test
    void soloSeAsignanPersonasConRolRevisor() {
        Review review = submitted("P-303");

        assertThrows(IllegalArgumentException.class, () -> service.assign(review.getId(), "doc", admin));
        assertEquals(0, service.get(review.getId()).getAssignments().size());
    }

    @Test
    void unUsuarioQueNoExisteNoSePuedeAsignar() {
        Review review = submitted("P-304");

        assertThrows(IllegalArgumentException.class, () -> service.assign(review.getId(), "fantasma", admin));
    }

    @Test
    void unRevisorInactivoNoSePuedeAsignar() {
        Review review = submitted("P-305");

        assertThrows(IllegalArgumentException.class, () -> service.assign(review.getId(), "dormido", admin));
    }

    @Test
    void noSeAsignaComoRevisorAQuienEnvioLaPregunta() {
        Review review = submitted("P-306"); // la envió ana

        assertThrows(IllegalArgumentException.class, () -> service.assign(review.getId(), "ana", admin));
        assertEquals(0, service.get(review.getId()).getAssignments().size());
    }

    @Test
    void asignarDosVecesAlMismoRevisorEsUnConflicto() {
        Review review = submitted("P-307");
        service.assign(review.getId(), "beto", admin);

        assertThrows(InvalidReviewOperationException.class, () -> service.assign(review.getId(), "beto", admin));
    }

    @Test
    void noSeAsignaEnUnaRevisionQueYaNoEstaPendiente() {
        Review review = submitted("P-308");
        service.take(review.getId(), beto);

        assertThrows(InvalidReviewOperationException.class, () -> service.assign(review.getId(), "carla", admin));
    }

    @Test
    void siElDirectorioDeUsuariosNoRespondeNoSeAsignaNada() {
        Review review = submitted("P-309");
        users.failWith = new UserDirectoryUnavailableException("sin auth", null);

        assertThrows(UserDirectoryUnavailableException.class, () -> service.assign(review.getId(), "beto", admin));
        assertEquals(0, service.get(review.getId()).getAssignments().size());
    }

    @Test
    void conRevisoresAsignadosSoloEllosTomanLaRevision() {
        Review review = submitted("P-310");
        service.assign(review.getId(), "beto", admin);

        assertThrows(ForbiddenOperationException.class, () -> service.take(review.getId(), carla));
        assertTrue(banco.calls.isEmpty(), "un rechazo local no debe llegar al Banco");
        assertEquals(ReviewStatus.EN_CURSO, service.take(review.getId(), beto).getStatus());
    }

    @Test
    void cadaRevisorVeSoloLasRevisionesQueTieneAsignadas() {
        Review r1 = submitted("P-311");
        Review r2 = submitted("P-312");
        submitted("P-313");
        service.assign(r1.getId(), "beto", admin);
        service.assign(r2.getId(), "beto", admin);
        service.assign(r2.getId(), "carla", admin);

        assertEquals(2, service.listAssignedTo("beto", null).size());
        assertEquals(1, service.listAssignedTo("carla", null).size());
        assertEquals(0, service.listAssignedTo("doc", null).size());
        assertEquals(2, service.listAssignedTo("beto", ReviewStatus.PENDIENTE).size());
        assertEquals(0, service.listAssignedTo("beto", ReviewStatus.COMPLETADA).size());
    }
}

package com.unicauca.lisw2t2g08.banco.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.unicauca.lisw2t2g08.banco.adapter.out.persistence.SQLiteEventOutbox;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionStateChangedEvent;
import com.unicauca.lisw2t2g08.banco.application.security.AdministratorTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.application.security.AuthorTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.application.security.ReviewerTransitionStrategy;
import com.unicauca.lisw2t2g08.banco.application.security.TransitionAuthorizer;
import com.unicauca.lisw2t2g08.banco.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.banco.domain.QuestionDraft;
import com.unicauca.lisw2t2g08.banco.domain.pipeline.QuestionPipeline;

/**
 * SCRUM-70: un evento que no se pudo publicar se reintenta después. Los casos centrales son el
 * broker caído y luego recuperado, y que el orden de los eventos no cambie por el reenvío.
 */
class ReliableEventPublisherTest {

    private static final Instant AT = Instant.parse("2026-12-06T10:00:00Z");

    private Connection connection;
    private SQLiteEventOutbox outbox;
    private RecordingEventPublisher broker;
    private ReliableEventPublisher publisher;

    @BeforeEach
    void setUp() throws Exception {
        connection = DriverManager.getConnection("jdbc:sqlite::memory:");
        SQLiteEventOutbox.createSchema(connection);
        outbox = new SQLiteEventOutbox(connection, new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
        broker = new RecordingEventPublisher();
        publisher = new ReliableEventPublisher(broker, outbox);
    }

    @AfterEach
    void tearDown() throws Exception {
        connection.close();
    }

    private static QuestionCreatedEvent created(String id) {
        return new QuestionCreatedEvent(id, "P-001", "ana", AT);
    }

    private static QuestionStateChangedEvent changed(String id) {
        return new QuestionStateChangedEvent(id, "P-001", "BORRADOR", "PENDIENTE_REVISION", "ana", AT);
    }

    @Test
    void conElBrokerDisponibleEntregaDeInmediatoYNoGuardaNada() {
        publisher.publish(created("e1"));
        publisher.publish(changed("e2"));

        assertEquals(List.of("e1", "e2"), broker.deliveredIds);
        assertFalse(outbox.hasPending());
    }

    @Test
    void conElBrokerCaidoElEventoQuedaGuardadoYNoSePierde() {
        broker.failing = true;

        publisher.publish(created("e1")); // no lanza: el cambio que lo originó ya está guardado

        assertTrue(broker.deliveredIds.isEmpty());
        assertEquals(List.of("e1"), outbox.pending(10).stream().map(s -> s.event().eventId()).toList());
    }

    @Test
    void elBrokerSeRecuperaYElEventoPendienteSeEntregaDespues() {
        broker.failing = true;
        publisher.publish(created("e1"));
        publisher.publish(changed("e2"));

        broker.failing = false;
        int delivered = publisher.flushPending();

        assertEquals(2, delivered);
        assertEquals(List.of("e1", "e2"), broker.deliveredIds);
        assertFalse(outbox.hasPending());
    }

    @Test
    void mientrasElBrokerSigueCaidoElReenvioFallaSinPerderNadaYCuentaIntentos() {
        broker.failing = true;
        publisher.publish(created("e1"));

        assertEquals(0, publisher.flushPending());
        assertEquals(0, publisher.flushPending());

        assertEquals(2, outbox.pending(10).get(0).attempts());
        assertTrue(broker.deliveredIds.isEmpty());
    }

    @Test
    void unEventoNuevoNoAdelantaALosPendientesAunqueElBrokerYaRespondaa() {
        broker.failing = true;
        publisher.publish(created("e1")); // queda pendiente
        broker.failing = false; // el broker vuelve, pero todavía no corrió el reenvío

        publisher.publish(changed("e2")); // debe ir detrás de e1, no delante
        assertTrue(broker.deliveredIds.isEmpty(), "e2 no puede llegar antes que e1");

        publisher.flushPending();

        assertEquals(List.of("e1", "e2"), broker.deliveredIds);
    }

    @Test
    void elReenvioSeDetieneEnElPrimerFalloParaConservarElOrden() {
        broker.failing = true;
        publisher.publish(created("e1"));
        publisher.publish(changed("e2"));
        publisher.publish(changed("e3"));

        // El broker acepta un solo evento y vuelve a caerse
        RecordingEventPublisher flaky = new RecordingEventPublisher() {
            @Override
            public void publish(QuestionStateChangedEvent event) {
                throw new IllegalStateException("broker caído de nuevo");
            }
        };
        ReliableEventPublisher second = new ReliableEventPublisher(flaky, outbox);

        // Con plazo: si el reenvío no se detuviera en el fallo reintentaría el mismo evento sin fin
        int delivered = assertTimeoutPreemptively(Duration.ofSeconds(5), second::flushPending);
        assertEquals(1, delivered); // e1 sí; e2 falla y e3 ni se intenta
        assertEquals(List.of("e1"), flaky.deliveredIds);
        assertEquals(List.of("e2", "e3"), outbox.pending(10).stream().map(s -> s.event().eventId()).toList());
    }

    @Test
    void cadaEventoSeEntregaUnaSolaVezAunqueSeReenvieVariasVeces() {
        broker.failing = true;
        publisher.publish(created("e1"));
        broker.failing = false;

        publisher.flushPending();
        publisher.flushPending();
        publisher.flushPending();

        assertEquals(List.of("e1"), broker.deliveredIds);
    }

    @Test
    void elReenvioSinPendientesNoHaceNada() {
        assertEquals(0, publisher.flushPending());
        assertTrue(broker.deliveredIds.isEmpty());
    }

    // ---- de punta a punta con el caso de uso real

    private QuestionService serviceWith(ReliableEventPublisher events) {
        return new QuestionService(new FakeQuestionRepository(), new QuestionPipeline(), events,
                Clock.fixed(AT, ZoneOffset.UTC), new TransitionAuthorizer(Map.of(
                        "AUTOR_PREGUNTAS", new AuthorTransitionStrategy(),
                        "REVISOR", new ReviewerTransitionStrategy(),
                        "ADMINISTRADOR", new AdministratorTransitionStrategy())));
    }

    private static QuestionDraft draft() {
        QuestionDraft draft = new QuestionDraft();
        draft.setName("Ciclo del agua");
        draft.setContext("Un estudiante observa cómo el agua de un lago se evapora durante el día.");
        draft.setDirectQuestion("¿Qué proceso físico describe mejor lo observado?");
        draft.setOptions(List.of("Evaporación", "Condensación", "Solidificación", "Sublimación", "Fusión"));
        draft.setCorrectIndex(0);
        draft.setJustification("La evaporación es el paso de líquido a gas.");
        draft.setBibliography("Física general, cap. 4");
        draft.setCompetence("Ciencias naturales");
        draft.setTopic("Termodinámica");
        draft.setSubtopic("Cambios de fase");
        draft.setDifficulty(DifficultyLevel.MEDIA);
        return draft;
    }

    @Test
    void crearYCambiarEstadoConElBrokerCaidoGuardaLaPreguntaYLosEventosLlegaranDespues() {
        QuestionService service = serviceWith(publisher);
        broker.failing = true;

        service.createQuestion(draft(), "ana");
        service.changeState("P-001", "PENDIENTE_REVISION", "ana", "AUTOR_PREGUNTAS");

        // el cambio quedó hecho aunque ningún evento haya salido
        assertEquals("PENDIENTE_REVISION", service.getQuestion("P-001").getState().getCode());
        assertTrue(broker.deliveredIds.isEmpty());

        broker.failing = false;
        publisher.flushPending();

        assertEquals(1, broker.created.size());
        assertEquals("P-001", broker.created.get(0).questionId());
        assertEquals(1, broker.stateChanged.size());
        assertEquals("PENDIENTE_REVISION", broker.stateChanged.get(0).newState());
        // creada primero, cambio de estado después: el orden de los hechos se conserva
        assertEquals(broker.created.get(0).eventId(), broker.deliveredIds.get(0));
    }
}

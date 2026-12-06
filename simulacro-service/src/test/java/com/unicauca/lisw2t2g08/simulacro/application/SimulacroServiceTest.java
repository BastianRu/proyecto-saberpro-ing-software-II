package com.unicauca.lisw2t2g08.simulacro.application;

import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.many;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.InsufficientQuestionsException;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;

/** Caso de uso «generar simulacro» con el Banco y la persistencia reemplazados por dobles. */
class SimulacroServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final AuthenticatedUser ANA = new AuthenticatedUser("ana", "ESTUDIANTE", "tok.sig");

    private FakeQuestionBankClient bank;
    private FakeSimulacroRepository repository;
    private SimulacroService service;

    @BeforeEach
    void setUp() {
        bank = new FakeQuestionBankClient();
        repository = new FakeSimulacroRepository();
        service = new SimulacroService(bank, repository, Clock.fixed(NOW, ZoneOffset.UTC), new Random(1),
                Duration.ofMinutes(45));
        bank.published.addAll(many(10, "Lectura", "T1", DifficultyLevel.MEDIA));
    }

    private static GenerateSimulacroCommand command(AuthenticatedUser user, String competence, String topic,
                                                    String difficulty, Integer quantity) {
        return new GenerateSimulacroCommand(user, competence, topic, difficulty, quantity);
    }

    @Test
    void generaYGuardaElSimulacroDelEstudiante() {
        Simulacro s = service.generate(command(ANA, null, null, null, 4));

        assertEquals("ana", s.studentLogin());
        assertEquals(4, s.quantity());
        assertEquals(Duration.ofMinutes(45), s.timeLimit());
        assertEquals(NOW, s.createdAt());
        assertSame(s, repository.saved.get(s.id()));
    }

    @Test
    void reenviaAlBancoElTokenDelEstudianteYElFiltro() {
        service.generate(command(ANA, "Lectura", "T1", "media", 2));

        FakeQuestionBankClient.Call call = bank.calls.get(0);
        assertEquals("tok.sig", call.token());
        assertEquals("Lectura", call.filter().competence());
        assertEquals(DifficultyLevel.MEDIA, call.filter().difficulty());
    }

    @Test
    void aunqueElBancoNoFiltreSoloEntranLasQueCumplen() {
        bank.published.addAll(many(10, "Razonamiento", "T9", DifficultyLevel.ALTA).stream()
                .map(q -> new com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion("R" + q.id(), q.name(),
                        q.context(), q.statement(), q.options(), q.correctIndex(), q.competence(), q.topic(),
                        q.difficulty())).toList());

        Simulacro s = service.generate(command(ANA, "Razonamiento", null, null, 10));

        assertTrue(s.questions().stream().allMatch(q -> q.competence().equals("Razonamiento")));
    }

    @Test
    void soloUnEstudiantePuedeGenerar() {
        for (String role : new String[] {"DOCENTE", "ADMINISTRADOR", "AUTOR_PREGUNTAS", "REVISOR"}) {
            AuthenticatedUser user = new AuthenticatedUser("x", role, "t");
            assertThrows(ForbiddenOperationException.class, () -> service.generate(command(user, null, null, null, 3)));
        }
        assertTrue(bank.calls.isEmpty(), "un rol no permitido no debe costar una llamada al Banco");
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void unaSolicitudInvalidaNoLlamaAlBanco() {
        assertThrows(IllegalArgumentException.class, () -> service.generate(command(ANA, null, null, null, null)));
        assertThrows(IllegalArgumentException.class, () -> service.generate(command(ANA, null, null, null, 0)));
        assertThrows(IllegalArgumentException.class, () -> service.generate(command(ANA, null, null, "IMPOSIBLE", 3)));

        assertTrue(bank.calls.isEmpty());
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void siNoHaySuficientesPreguntasInformaCuantasHayYNoGuarda() {
        InsufficientQuestionsException e = assertThrows(InsufficientQuestionsException.class,
                () -> service.generate(command(ANA, null, null, null, 25)));

        assertEquals(25, e.getRequested());
        assertEquals(10, e.getAvailable());
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void siElBancoNoRespondeNoSeGuardaNada() {
        bank.failWith = new QuestionBankUnavailableException("caído", null);

        assertThrows(QuestionBankUnavailableException.class, () -> service.generate(command(ANA, null, null, null, 3)));
        assertTrue(repository.saved.isEmpty());
    }

    @Test
    void dosSimulacrosDelMismoEstudianteSonDistintos() {
        Simulacro first = service.generate(command(ANA, null, null, null, 3));
        Simulacro second = service.generate(command(ANA, null, null, null, 3));

        assertEquals(2, repository.saved.size());
        assertTrue(!first.id().equals(second.id()));
    }
}

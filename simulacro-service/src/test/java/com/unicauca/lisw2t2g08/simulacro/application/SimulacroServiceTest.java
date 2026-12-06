package com.unicauca.lisw2t2g08.simulacro.application;

import static com.unicauca.lisw2t2g08.simulacro.domain.Questions.many;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Random;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.InsufficientQuestionsException;
import com.unicauca.lisw2t2g08.simulacro.domain.Score;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroClosedException;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroNotFoundException;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroStatus;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.AnswerQuestionCommand;

/** Caso de uso «generar simulacro» con el Banco y la persistencia reemplazados por dobles. */
class SimulacroServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final AuthenticatedUser ANA = new AuthenticatedUser("ana", "ESTUDIANTE", "tok.sig");

    private FakeQuestionBankClient bank;
    private FakeSimulacroRepository repository;
    private MutableClock clock;
    private SimulacroService service;

    @BeforeEach
    void setUp() {
        bank = new FakeQuestionBankClient();
        repository = new FakeSimulacroRepository();
        clock = new MutableClock(NOW);
        service = new SimulacroService(bank, repository, clock, new Random(1), Duration.ofMinutes(45));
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
        assertEquals(s, repository.saved.get(s.id()));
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

    // ---- HU06.2: resolver y calificar

    private static final AuthenticatedUser BETO = new AuthenticatedUser("beto", "ESTUDIANTE", "t2");

    // Genera un simulacro de 4 preguntas P-xxx (la opción correcta de todas es la 2)
    private Simulacro generated() {
        return service.generate(command(ANA, null, null, null, 4));
    }

    private Simulacro answer(AuthenticatedUser user, Simulacro s, String questionId, Integer option) {
        return service.answer(new AnswerQuestionCommand(user, s.id(), questionId, option));
    }

    @Test
    void elDuenoConsultaSuSimulacroEnCurso() {
        Simulacro s = generated();

        Simulacro read = service.get(ANA, s.id());

        assertEquals(SimulacroStatus.EN_CURSO, read.status());
    }

    @Test
    void responderQuedaGuardado() {
        Simulacro s = generated();
        String first = s.questions().get(0).id();

        answer(ANA, s, first, 1);

        assertEquals(1, service.get(ANA, s.id()).answers().get(first));
    }

    @Test
    void enviarCalificaYGuarda() {
        Simulacro s = generated();
        answer(ANA, s, s.questions().get(0).id(), 2);
        answer(ANA, s, s.questions().get(1).id(), 2);
        clock.advance(Duration.ofMinutes(10));

        Simulacro graded = service.submit(ANA, s.id());

        assertEquals(new Score(2, 4), graded.score().orElseThrow());
        assertEquals(SimulacroStatus.CALIFICADO, repository.saved.get(s.id()).status());
        assertEquals(NOW.plus(Duration.ofMinutes(10)), repository.saved.get(s.id()).submittedAt());
    }

    @Test
    void lasSinResponderCuentanComoIncorrectas() {
        Simulacro s = generated();

        assertEquals(new Score(0, 4), service.submit(ANA, s.id()).score().orElseThrow());
    }

    @Test
    void unSimulacroCalificadoNoSeModifica() {
        Simulacro s = generated();
        service.submit(ANA, s.id());

        assertThrows(SimulacroClosedException.class, () -> answer(ANA, s, s.questions().get(0).id(), 2));
        assertThrows(SimulacroClosedException.class, () -> service.submit(ANA, s.id()));
    }

    @Test
    void alAgotarseElTiempoSeCalificaSolaConLoRespondido() {
        Simulacro s = generated();
        answer(ANA, s, s.questions().get(0).id(), 2);
        clock.advance(Duration.ofMinutes(46)); // el límite es de 45

        Simulacro read = service.get(ANA, s.id());

        assertEquals(SimulacroStatus.CALIFICADO, read.status());
        assertEquals(new Score(1, 4), read.score().orElseThrow());
        assertEquals(NOW.plus(Duration.ofMinutes(45)), read.submittedAt(), "queda con la hora del vencimiento");
        assertEquals(SimulacroStatus.CALIFICADO, repository.saved.get(s.id()).status(), "y queda guardado");
    }

    @Test
    void despuesDelVencimientoNoSeAceptanRespuestasPeroSiQuedaCalificado() {
        Simulacro s = generated();
        clock.advance(Duration.ofMinutes(50));

        assertThrows(SimulacroClosedException.class, () -> answer(ANA, s, s.questions().get(0).id(), 2));

        assertEquals(SimulacroStatus.CALIFICADO, repository.saved.get(s.id()).status());
        assertTrue(repository.saved.get(s.id()).answers().isEmpty(), "la respuesta tardía no cuenta");
    }

    @Test
    void enviarTardeEsConflictoPeroLaCalificacionQuedaGuardada() {
        Simulacro s = generated();
        answer(ANA, s, s.questions().get(0).id(), 2);
        clock.advance(Duration.ofMinutes(60));

        assertThrows(SimulacroClosedException.class, () -> service.submit(ANA, s.id()));

        assertEquals(new Score(1, 4), repository.saved.get(s.id()).score().orElseThrow());
    }

    @Test
    void elResultadoNoCambiaSeaCualSeaElMomentoEnQueSeConsulta() {
        Simulacro s = generated();
        answer(ANA, s, s.questions().get(0).id(), 2);
        clock.advance(Duration.ofMinutes(46));
        Score early = service.get(ANA, s.id()).score().orElseThrow();
        clock.advance(Duration.ofDays(30));

        assertEquals(early, service.get(ANA, s.id()).score().orElseThrow());
    }

    @Test
    void soloElDuenoPuedeUsarElSimulacro() {
        Simulacro s = generated();

        assertThrows(ForbiddenOperationException.class, () -> service.get(BETO, s.id()));
        assertThrows(ForbiddenOperationException.class, () -> answer(BETO, s, s.questions().get(0).id(), 2));
        assertThrows(ForbiddenOperationException.class, () -> service.submit(BETO, s.id()));
        assertTrue(repository.saved.get(s.id()).answers().isEmpty(), "un intento ajeno no cambia ningún dato");
    }

    @Test
    void otroRolNoPuedeConsultarNiResolver() {
        Simulacro s = generated();
        AuthenticatedUser doc = new AuthenticatedUser("ana", "DOCENTE", "t");

        assertThrows(ForbiddenOperationException.class, () -> service.get(doc, s.id()));
        assertThrows(ForbiddenOperationException.class, () -> service.submit(doc, s.id()));
    }

    @Test
    void unSimulacroInexistenteEs404() {
        assertThrows(SimulacroNotFoundException.class, () -> service.get(ANA, "no-existe"));
        assertThrows(SimulacroNotFoundException.class, () -> service.submit(ANA, "no-existe"));
    }

    // ---- HU06.3: historial

    @Test
    void elHistorialListaSoloLosSimulacrosDelEstudianteDelMasRecienteAlMasAntiguo() {
        Simulacro first = generated();
        clock.advance(Duration.ofMinutes(1));
        Simulacro second = generated();
        clock.advance(Duration.ofMinutes(1));
        service.generate(command(BETO, null, null, null, 3));

        var history = service.history(ANA);

        assertEquals(java.util.List.of(second.id(), first.id()), history.stream().map(Simulacro::id).toList());
        assertTrue(history.stream().allMatch(s -> s.studentLogin().equals("ana")));
    }

    @Test
    void elHistorialMuestraElPuntajeDeLosCalificadosYNadaDeLosEnCurso() {
        Simulacro done = generated();
        answer(ANA, done, done.questions().get(0).id(), 2);
        service.submit(ANA, done.id());
        clock.advance(Duration.ofMinutes(1));
        Simulacro running = generated();

        var history = service.history(ANA);

        assertEquals(running.id(), history.get(0).id());
        assertEquals(SimulacroStatus.EN_CURSO, history.get(0).status());
        assertTrue(history.get(0).score().isEmpty());
        assertEquals(new Score(1, 4), history.get(1).score().orElseThrow());
    }

    @Test
    void elHistorialMuestraCalificadoUnSimulacroVencidoSinGuardarNada() {
        Simulacro s = generated();
        answer(ANA, s, s.questions().get(0).id(), 2);
        clock.advance(Duration.ofMinutes(50)); // el límite es de 45

        Simulacro listed = service.history(ANA).get(0);

        assertEquals(new Score(1, 4), listed.score().orElseThrow());
        assertEquals(NOW.plus(Duration.ofMinutes(45)), listed.submittedAt());
        assertEquals(SimulacroStatus.EN_CURSO, repository.saved.get(s.id()).status(),
                "listar no escribe: el cierre se guarda al abrir el simulacro");
    }

    @Test
    void sinSimulacrosElHistorialEstaVacio() {
        assertTrue(service.history(ANA).isEmpty());
    }

    @Test
    void soloUnEstudiantePuedeVerSuHistorial() {
        generated();

        for (String role : new String[] {"DOCENTE", "ADMINISTRADOR", "AUTOR_PREGUNTAS", "REVISOR"}) {
            AuthenticatedUser user = new AuthenticatedUser("ana", role, "t");
            assertThrows(ForbiddenOperationException.class, () -> service.history(user), role);
        }
    }

    @Test
    void unaRespuestaInvalidaNoCambiaNada() {
        Simulacro s = generated();

        assertThrows(IllegalArgumentException.class, () -> answer(ANA, s, "P-999", 1));
        assertThrows(IllegalArgumentException.class, () -> answer(ANA, s, s.questions().get(0).id(), 9));
        assertTrue(repository.saved.get(s.id()).answers().isEmpty());
        assertEquals(SimulacroStatus.EN_CURSO, repository.saved.get(s.id()).status());
    }
}

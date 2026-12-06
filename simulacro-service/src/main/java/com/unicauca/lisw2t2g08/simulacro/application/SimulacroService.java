package com.unicauca.lisw2t2g08.simulacro.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.unicauca.lisw2t2g08.simulacro.application.port.in.AnswerQuestionCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.ISimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.IQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.application.security.AuthenticatedUser;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroBuilder;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroNotFoundException;

/**
 * Casos de uso de Simulacros. Orquesta: comprueba el rol, valida la solicitud, pide al Banco las
 * preguntas publicadas, arma el simulacro con {@link SimulacroBuilder} y lo guarda; y permite
 * resolverlo (responder, enviar, consultar). Las reglas de selección y de calificación viven en el
 * dominio; aquí solo se coordina.
 *
 * <p><b>Calificación por vencimiento.</b> No hay un proceso en segundo plano: cada vez que se
 * carga un simulacro se comprueba si su tiempo se agotó y, de ser así, se califica y se guarda
 * antes de continuar. Como queda con la hora del vencimiento, el resultado es el mismo sin
 * importar cuándo se consulte.
 *
 * <p><b>Concurrencia.</b> Las operaciones que leen y luego modifican un simulacro son
 * {@code synchronized}: el servicio corre en una sola instancia con una conexión SQLite compartida
 * (ADR-002), así que esto basta para que dos envíos simultáneos no califiquen dos veces.
 */
public class SimulacroService implements ISimulacroService {

    static final String STUDENT_ROLE = "ESTUDIANTE";

    private final IQuestionBankClient questionBank;
    private final ISimulacroRepository repository;
    private final Clock clock;
    private final Random random;
    private final Duration timeLimit;

    /**
     * @param timeLimit tiempo máximo que se asigna a cada simulacro nuevo.
     */
    public SimulacroService(IQuestionBankClient questionBank, ISimulacroRepository repository,
                            Clock clock, Random random, Duration timeLimit) {
        this.questionBank = questionBank;
        this.repository = repository;
        this.clock = clock;
        this.random = random;
        this.timeLimit = timeLimit;
    }

    @Override
    public Simulacro generate(GenerateSimulacroCommand command) {
        requireStudent(command.user());
        SimulacroFilter filter = new SimulacroFilter(command.competence(), command.topic(),
                parseDifficulty(command.difficulty()));

        SimulacroBuilder builder = new SimulacroBuilder(random)
                .forStudent(command.user().login())
                .withFilter(filter)
                .withQuantity(command.quantity())
                .withTimeLimit(timeLimit)
                .createdAt(clock.instant());
        // Se valida antes de llamar al Banco: una solicitud inválida no debe costar una llamada de red
        builder.ensureComplete();

        List<ExamQuestion> published = questionBank.findPublished(filter, command.user().token());
        Simulacro simulacro = builder.build(published);
        repository.save(simulacro);
        return simulacro;
    }

    @Override
    public synchronized Simulacro get(AuthenticatedUser user, String simulacroId) {
        return loadOwned(user, simulacroId);
    }

    @Override
    public synchronized Simulacro answer(AnswerQuestionCommand command) {
        Simulacro simulacro = loadOwned(command.user(), command.simulacroId());
        simulacro.answer(command.questionId(), command.option(), clock.instant());
        repository.update(simulacro);
        return simulacro;
    }

    @Override
    public synchronized Simulacro submit(AuthenticatedUser user, String simulacroId) {
        Simulacro simulacro = loadOwned(user, simulacroId);
        simulacro.submit(clock.instant());
        repository.update(simulacro);
        return simulacro;
    }

    // Solo lectura: el cierre por vencimiento se hace sobre las copias cargadas y no se guarda.
    // Es seguro porque la calificación depende solo de lo respondido y de la hora del vencimiento
    // (no del momento en que se consulta); queda guardada cuando el estudiante abre el simulacro.
    @Override
    public List<Simulacro> history(AuthenticatedUser user) {
        requireStudent(user);
        List<Simulacro> simulacros = repository.findByStudent(user.login());
        Instant now = clock.instant();
        simulacros.forEach(s -> s.closeIfExpired(now));
        return simulacros;
    }

    // Orden de comprobaciones: rol (403), existencia (404), dueño (403); luego el vencimiento
    private Simulacro loadOwned(AuthenticatedUser user, String simulacroId) {
        requireStudent(user);
        Simulacro simulacro = repository.findById(simulacroId)
                .orElseThrow(() -> new SimulacroNotFoundException(simulacroId));
        if (!simulacro.studentLogin().equals(user.login())) {
            throw new ForbiddenOperationException("Este simulacro pertenece a otro estudiante");
        }
        if (simulacro.closeIfExpired(clock.instant())) {
            repository.update(simulacro);
        }
        return simulacro;
    }

    private static void requireStudent(AuthenticatedUser user) {
        if (!STUDENT_ROLE.equals(user.role())) {
            throw new ForbiddenOperationException(
                    "Solo un estudiante puede usar los simulacros; el rol " + user.role() + " no puede");
        }
    }

    private static DifficultyLevel parseDifficulty(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return DifficultyLevel.valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Dificultad inválida: " + text + " (use BAJA, MEDIA o ALTA)");
        }
    }
}

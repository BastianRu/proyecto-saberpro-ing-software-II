package com.unicauca.lisw2t2g08.simulacro.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.unicauca.lisw2t2g08.simulacro.application.port.in.GenerateSimulacroCommand;
import com.unicauca.lisw2t2g08.simulacro.application.port.in.ISimulacroService;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.IQuestionBankClient;
import com.unicauca.lisw2t2g08.simulacro.application.port.out.ISimulacroRepository;
import com.unicauca.lisw2t2g08.simulacro.domain.DifficultyLevel;
import com.unicauca.lisw2t2g08.simulacro.domain.ExamQuestion;
import com.unicauca.lisw2t2g08.simulacro.domain.ForbiddenOperationException;
import com.unicauca.lisw2t2g08.simulacro.domain.Simulacro;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroBuilder;
import com.unicauca.lisw2t2g08.simulacro.domain.SimulacroFilter;

/**
 * Casos de uso de Simulacros. Orquesta: comprueba el rol, valida la solicitud, pide al Banco las
 * preguntas publicadas, arma el simulacro con {@link SimulacroBuilder} y lo guarda. Las reglas de
 * selección viven en el dominio; aquí solo se coordina.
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
        if (!STUDENT_ROLE.equals(command.user().role())) {
            throw new ForbiddenOperationException(
                    "Solo un estudiante puede generar simulacros; el rol " + command.user().role() + " no puede");
        }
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

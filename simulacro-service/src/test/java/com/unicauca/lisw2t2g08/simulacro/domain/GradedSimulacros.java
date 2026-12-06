package com.unicauca.lisw2t2g08.simulacro.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Fábrica de simulacros con respuestas para las pruebas de seguimiento. Cada celda es
 * {@code "competencia:opción"}: la opción 2 es la correcta (ver {@link Questions}), otra opción es
 * un error y {@code -1} deja la pregunta sin responder. Ejemplo: {@code "Lectura:2"}, {@code "Lectura:0"}.
 */
public final class GradedSimulacros {

    public static final Duration LIMIT = Duration.ofMinutes(60);

    private GradedSimulacros() {
    }

    /** @return simulacro en curso con las respuestas indicadas, generado en {@code created}. */
    public static Simulacro inProgress(String id, String student, Instant created, String... cells) {
        List<ExamQuestion> questions = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) {
            questions.add(Questions.question("Q" + i, competence(cells[i]), "Tema", DifficultyLevel.MEDIA));
        }
        Simulacro simulacro = new Simulacro(id, student, null, questions, LIMIT, created);
        for (int i = 0; i < cells.length; i++) {
            int option = option(cells[i]);
            if (option >= 0) {
                simulacro.answer("Q" + i, option, created.plusSeconds(10));
            }
        }
        return simulacro;
    }

    /** @return simulacro ya enviado (calificado) un minuto después de generarse. */
    public static Simulacro graded(String id, String student, Instant created, String... cells) {
        Simulacro simulacro = inProgress(id, student, created, cells);
        simulacro.submit(created.plusSeconds(60));
        return simulacro;
    }

    private static String competence(String cell) {
        return cell.substring(0, cell.lastIndexOf(':'));
    }

    private static int option(String cell) {
        return Integer.parseInt(cell.substring(cell.lastIndexOf(':') + 1));
    }
}

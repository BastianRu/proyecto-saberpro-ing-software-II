package com.unicauca.lisw2t2g08.simulacro.domain;

/**
 * Desempeño en una competencia, acumulado sobre simulacros calificados.
 *
 * <p>Una pregunta sin responder cuenta como incorrecta (igual que en el puntaje del simulacro),
 * por eso el porcentaje se calcula sobre {@code total} y no sobre {@code answered}. {@code answered}
 * solo sirve para decidir si hay evidencia suficiente para evaluar la competencia.
 *
 * @param competence nombre de la competencia, tal como llegó del Banco.
 * @param total      preguntas de esta competencia presentadas en los simulacros calificados.
 * @param answered   de ellas, las que el estudiante respondió.
 * @param correct    de ellas, las que acertó.
 * @param evaluated  true si {@code answered} alcanza el mínimo; si no, el porcentaje no es concluyente.
 */
public record CompetencePerformance(String competence, int total, int answered, int correct, boolean evaluated) {

    public CompetencePerformance {
        if (total <= 0 || answered < 0 || answered > total || correct < 0 || correct > answered) {
            throw new IllegalArgumentException("Desempeño inválido en " + competence + ": total=" + total
                    + ", respondidas=" + answered + ", acertadas=" + correct);
        }
    }

    /** @return porcentaje de aciertos entre 0 y 100, con un decimal (acertadas sobre presentadas). */
    public double percentage() {
        return new Score(correct, total).percentage();
    }
}

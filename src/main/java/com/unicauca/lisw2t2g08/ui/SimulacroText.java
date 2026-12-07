package com.unicauca.lisw2t2g08.ui;

import com.unicauca.lisw2t2g08.domain.Simulacro;

/**
 * Textos que las ventanas de simulacros muestran. Son funciones puras sobre el modelo (no tocan
 * controles), por eso se prueban sin el toolkit gráfico.
 */
final class SimulacroText {

    private SimulacroText() {
    }

    /** @return la opción con su letra: {@code A. texto}. */
    static String option(int index, String text) {
        return (char) ('A' + index) + ". " + text;
    }

    /** @return {@code 3 de 5 (60,0 %)}, o «-» si todavía no se calificó. */
    static String score(Simulacro.Score score) {
        return score == null ? "-" : score.correct() + " de " + score.total() + " (" + Fx.percent(score.percentage()) + ")";
    }

    /** @return cuántas preguntas tienen una opción marcada. */
    static long answered(Simulacro simulacro) {
        return simulacro.questions().stream().filter(q -> q.selectedOption() != null).count();
    }

    /**
     * Detalle de un simulacro calificado: el puntaje y, por pregunta, qué marcó la persona y cuál era la
     * correcta. Las preguntas sin responder cuentan como incorrectas, y así se muestran.
     */
    static String results(Simulacro simulacro) {
        StringBuilder text = new StringBuilder();
        text.append("Puntaje: ").append(score(simulacro.score())).append(System.lineSeparator());
        text.append("Calificado: ").append(Fx.when(simulacro.submittedAt())).append(System.lineSeparator())
                .append(System.lineSeparator());
        int number = 1;
        for (Simulacro.Question q : simulacro.questions()) {
            boolean unanswered = q.selectedOption() == null;
            String verdict = unanswered ? "Sin responder" : Boolean.TRUE.equals(q.correct()) ? "Acertó" : "Falló";
            text.append(number++).append(". [").append(verdict).append("] ").append(q.statement())
                    .append(System.lineSeparator());
            text.append("   Tu respuesta: ")
                    .append(unanswered ? "-" : optionOrDash(q, q.selectedOption())).append(System.lineSeparator());
            if (!Boolean.TRUE.equals(q.correct())) {
                text.append("   Respuesta correcta: ").append(optionOrDash(q, q.correctOption()))
                        .append(System.lineSeparator());
            }
            text.append(System.lineSeparator());
        }
        return text.toString();
    }

    private static String optionOrDash(Simulacro.Question q, Integer index) {
        return index == null || index < 0 || index >= q.options().size() ? "-" : option(index, q.options().get(index));
    }
}

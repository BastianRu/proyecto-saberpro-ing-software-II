package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;
import java.util.List;

/**
 * Simulacro completo, como lo entrega simulacro-service: las preguntas que se resuelven, el tiempo que
 * queda y, una vez calificado, el puntaje y cuáles se acertaron.
 *
 * <p>Mientras está en curso, el servicio no revela la opción correcta: {@link Question#correct()} y
 * {@link Question#correctOption()} son {@code null} hasta que se califica.
 *
 * @param remainingSeconds tiempo que quedaba al momento de la respuesta; 0 si ya no corre.
 * @param score            {@code null} mientras está en curso.
 */
public record Simulacro(String id, String student, SimulacroStatus status, Instant createdAt, Instant deadline,
                        long timeLimitSeconds, long remainingSeconds, int quantity, Filter filter,
                        List<Question> questions, Score score, Instant submittedAt) {

    public Simulacro {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }

    /** Pregunta del simulacro; {@code selectedOption}, {@code correct} y {@code correctOption} pueden ser null. */
    public record Question(String id, String name, String context, String statement, List<String> options,
                           String competence, String topic, String difficulty, Integer selectedOption,
                           Boolean correct, Integer correctOption) {
        public Question {
            options = options == null ? List.of() : List.copyOf(options);
        }
    }

    /** Filtros con los que se generó; cada uno es {@code null} si no se usó. */
    public record Filter(String competence, String topic, String difficulty) {

        /** @return los filtros usados en una línea legible, o «Sin filtros». */
        public String describe() {
            List<String> parts = new java.util.ArrayList<>();
            if (competence != null) {
                parts.add("competencia: " + competence);
            }
            if (topic != null) {
                parts.add("tema: " + topic);
            }
            if (difficulty != null) {
                parts.add("dificultad: " + difficulty);
            }
            return parts.isEmpty() ? "Sin filtros" : String.join(", ", parts);
        }
    }

    /** Puntaje de un simulacro calificado. */
    public record Score(int correct, int total, double percentage) { }
}

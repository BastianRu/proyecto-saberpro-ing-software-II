package com.unicauca.lisw2t2g08.simulacro.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Raíz del agregado: un simulacro ya armado para un estudiante. Es inmutable y siempre válido:
 * no existe un {@code Simulacro} sin estudiante, sin preguntas o con tiempo no positivo. La forma
 * normal de crearlo es {@link SimulacroBuilder}.
 *
 * @param id          identificador único (UUID).
 * @param studentLogin login del estudiante dueño del simulacro.
 * @param filter      filtros con que se generó.
 * @param questions   preguntas elegidas, sin repetirse, en el orden en que se presentan.
 * @param timeLimit   tiempo máximo para resolverlo (lo usa la calificación, HU06.2).
 * @param createdAt   momento de generación.
 */
public record Simulacro(String id, String studentLogin, SimulacroFilter filter,
                        List<ExamQuestion> questions, Duration timeLimit, Instant createdAt) {

    /** Valida las invariantes y vuelve inmutable la lista de preguntas. */
    public Simulacro {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("El id del simulacro es obligatorio");
        }
        if (studentLogin == null || studentLogin.isBlank()) {
            throw new IllegalArgumentException("El estudiante del simulacro es obligatorio");
        }
        if (questions == null || questions.isEmpty()) {
            throw new IllegalArgumentException("Un simulacro necesita al menos una pregunta");
        }
        if (timeLimit == null || timeLimit.isZero() || timeLimit.isNegative()) {
            throw new IllegalArgumentException("El tiempo máximo del simulacro debe ser positivo");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("La fecha de generación es obligatoria");
        }
        Set<String> ids = new HashSet<>();
        for (ExamQuestion question : questions) {
            if (!ids.add(question.id())) {
                throw new IllegalArgumentException("La pregunta " + question.id() + " está repetida en el simulacro");
            }
        }
        filter = filter == null ? SimulacroFilter.none() : filter;
        questions = List.copyOf(questions);
    }

    /** @return cantidad de preguntas del simulacro. */
    public int quantity() {
        return questions.size();
    }
}

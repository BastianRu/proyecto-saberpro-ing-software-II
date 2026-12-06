package com.unicauca.lisw2t2g08.simulacro.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Raíz del agregado: un simulacro de un estudiante, desde que se genera hasta que se califica.
 *
 * <p>Invariantes que protege:
 * <ul>
 *   <li>Siempre tiene estudiante, al menos una pregunta (sin repetirse) y un tiempo máximo positivo.</li>
 *   <li>Solo se responde y se envía mientras está {@code EN_CURSO} y antes del vencimiento
 *       ({@link #deadline()}).</li>
 *   <li>Una pregunta tiene a lo sumo una respuesta; responder de nuevo la reemplaza.</li>
 *   <li>Calificado, queda cerrado: no admite más respuestas ni un segundo envío.</li>
 *   <li>Una pregunta sin responder cuenta como incorrecta.</li>
 * </ul>
 *
 * <p>La forma normal de crearlo es {@link SimulacroBuilder}. El tiempo corre desde la generación
 * ({@code createdAt}), que es cuando el estudiante recibe las preguntas.
 */
public final class Simulacro {

    private final String id;
    private final String studentLogin;
    private final SimulacroFilter filter;
    private final List<ExamQuestion> questions;
    private final Duration timeLimit;
    private final Instant createdAt;

    private SimulacroStatus status = SimulacroStatus.EN_CURSO;
    private final Map<String, Integer> answers = new LinkedHashMap<>();
    private Instant submittedAt;

    /**
     * Crea un simulacro recién generado: en curso y sin respuestas.
     *
     * @param id           identificador único (UUID).
     * @param studentLogin login del estudiante dueño.
     * @param filter       filtros con que se generó; null equivale a «sin filtros».
     * @param questions    preguntas elegidas, sin repetirse, en el orden en que se presentan.
     * @param timeLimit    tiempo máximo para resolverlo.
     * @param createdAt    momento de generación; desde aquí corre el tiempo.
     */
    public Simulacro(String id, String studentLogin, SimulacroFilter filter, List<ExamQuestion> questions,
                     Duration timeLimit, Instant createdAt) {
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
        this.id = id;
        this.studentLogin = studentLogin;
        this.filter = filter == null ? SimulacroFilter.none() : filter;
        this.questions = List.copyOf(questions);
        this.timeLimit = timeLimit;
        this.createdAt = createdAt;
    }

    /**
     * Reconstruye un simulacro desde su estado guardado, validando que sea coherente.
     *
     * @param status      estado guardado.
     * @param answers     respuestas registradas: id de pregunta a índice de la opción marcada.
     * @param submittedAt momento de calificación; obligatorio si el estado es CALIFICADO.
     */
    public static Simulacro reconstitute(String id, String studentLogin, SimulacroFilter filter,
                                         List<ExamQuestion> questions, Duration timeLimit, Instant createdAt,
                                         SimulacroStatus status, Map<String, Integer> answers, Instant submittedAt) {
        Simulacro simulacro = new Simulacro(id, studentLogin, filter, questions, timeLimit, createdAt);
        for (Map.Entry<String, Integer> answer : answers.entrySet()) {
            simulacro.recordAnswer(answer.getKey(), answer.getValue());
        }
        if (status == SimulacroStatus.CALIFICADO) {
            if (submittedAt == null) {
                throw new IllegalArgumentException("Un simulacro calificado necesita su fecha de calificación");
            }
            simulacro.grade(submittedAt);
        }
        return simulacro;
    }

    /**
     * Registra o reemplaza la respuesta a una pregunta.
     *
     * @param questionId pregunta que se responde.
     * @param option     índice (desde 0) de la opción marcada.
     * @param now        momento actual.
     * @throws SimulacroClosedException si ya está calificado o se agotó el tiempo.
     * @throws IllegalArgumentException si la pregunta no es del simulacro o la opción no existe.
     */
    public void answer(String questionId, Integer option, Instant now) {
        ensureOpen(now);
        recordAnswer(questionId, option);
    }

    /**
     * Envía las respuestas registradas y califica el simulacro.
     *
     * @param now momento de envío.
     * @return el puntaje.
     * @throws SimulacroClosedException si ya está calificado o se agotó el tiempo.
     */
    public Score submit(Instant now) {
        ensureOpen(now);
        grade(now);
        return score().orElseThrow();
    }

    /**
     * Califica automáticamente el simulacro si se agotó su tiempo sin que se enviara. Queda con la
     * hora del vencimiento, no con la del momento en que se detecta, de modo que el resultado sea
     * el mismo sin importar cuándo se consulte.
     *
     * @param now momento actual.
     * @return true si esta llamada lo calificó.
     */
    public boolean closeIfExpired(Instant now) {
        if (status == SimulacroStatus.EN_CURSO && isExpiredAt(now)) {
            grade(deadline());
            return true;
        }
        return false;
    }

    private void recordAnswer(String questionId, Integer option) {
        ExamQuestion question = questions.stream().filter(q -> q.id().equals(questionId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "La pregunta " + questionId + " no pertenece al simulacro " + id));
        if (option == null) {
            throw new IllegalArgumentException("Falta la opción elegida");
        }
        if (option < 0 || option >= question.options().size()) {
            throw new IllegalArgumentException("La opción " + option + " no existe en la pregunta " + questionId
                    + " (hay " + question.options().size() + " opciones, numeradas desde 0)");
        }
        answers.put(questionId, option);
    }

    private void ensureOpen(Instant now) {
        if (status == SimulacroStatus.CALIFICADO) {
            throw new SimulacroClosedException("El simulacro ya fue calificado y no se puede modificar");
        }
        if (isExpiredAt(now)) {
            throw new SimulacroClosedException("Se agotó el tiempo máximo del simulacro");
        }
    }

    private void grade(Instant at) {
        status = SimulacroStatus.CALIFICADO;
        submittedAt = at;
    }

    /** @return momento en que vence el tiempo máximo. */
    public Instant deadline() {
        return createdAt.plus(timeLimit);
    }

    /** @return true si en ese momento el tiempo máximo ya se agotó. */
    public boolean isExpiredAt(Instant now) {
        return !now.isBefore(deadline());
    }

    /**
     * @param now momento actual.
     * @return tiempo que queda para resolverlo; cero si ya venció o está calificado.
     */
    public Duration remaining(Instant now) {
        if (status == SimulacroStatus.CALIFICADO || isExpiredAt(now)) {
            return Duration.ZERO;
        }
        return Duration.between(now, deadline());
    }

    /** @return puntaje, solo si el simulacro está calificado. */
    public Optional<Score> score() {
        if (status != SimulacroStatus.CALIFICADO) {
            return Optional.empty();
        }
        int correct = (int) results().stream().filter(QuestionResult::correct).count();
        return Optional.of(new Score(correct, questions.size()));
    }

    /** @return resultado por pregunta, en el orden del simulacro; vacío mientras no esté calificado. */
    public List<QuestionResult> results() {
        if (status != SimulacroStatus.CALIFICADO) {
            return List.of();
        }
        return questions.stream().map(q -> {
            Integer selected = answers.get(q.id());
            return new QuestionResult(q.id(), selected, q.correctIndex(), selected != null && selected == q.correctIndex());
        }).toList();
    }

    public String id() {
        return id;
    }

    public String studentLogin() {
        return studentLogin;
    }

    public SimulacroFilter filter() {
        return filter;
    }

    public List<ExamQuestion> questions() {
        return questions;
    }

    public Duration timeLimit() {
        return timeLimit;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** @return cantidad de preguntas del simulacro. */
    public int quantity() {
        return questions.size();
    }

    public SimulacroStatus status() {
        return status;
    }

    /** @return momento de calificación, o null mientras está en curso. */
    public Instant submittedAt() {
        return submittedAt;
    }

    /** @return respuestas registradas hasta ahora (id de pregunta a opción), de solo lectura. */
    public Map<String, Integer> answers() {
        return Collections.unmodifiableMap(answers);
    }

    /** Dos simulacros son el mismo si tienen el mismo id (identidad de entidad). */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Simulacro s && id.equals(s.id));
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}

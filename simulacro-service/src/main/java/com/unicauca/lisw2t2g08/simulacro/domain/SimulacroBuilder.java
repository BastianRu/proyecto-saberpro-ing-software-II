package com.unicauca.lisw2t2g08.simulacro.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Patrón Builder (GoF): arma un {@link Simulacro} paso a paso (estudiante, filtros, cantidad,
 * tiempo máximo) y solo lo entrega cuando está completo y es válido. Así el resto del código nunca
 * maneja un simulacro a medias.
 *
 * <p>La elección de preguntas delega en {@link SelectionCriterion} (Strategy): el Builder aplica
 * todos los criterios registrados sin saber cuáles son, y luego sortea entre las elegibles con el
 * {@link Random} recibido (inyectable para que las pruebas sean reproducibles).
 *
 * <p>No es seguro entre hilos: se crea uno por cada simulacro.
 */
public class SimulacroBuilder {

    private final Random random;
    private final List<SelectionCriterion> extraCriteria = new ArrayList<>();
    private String studentLogin;
    private SimulacroFilter filter = SimulacroFilter.none();
    private Integer quantity;
    private Duration timeLimit;
    private Instant createdAt;

    /** @param random fuente de azar para el sorteo de preguntas. */
    public SimulacroBuilder(Random random) {
        if (random == null) {
            throw new IllegalArgumentException("La fuente de azar es obligatoria");
        }
        this.random = random;
    }

    /** @param studentLogin login del estudiante dueño del simulacro. */
    public SimulacroBuilder forStudent(String studentLogin) {
        this.studentLogin = studentLogin;
        return this;
    }

    /** @param filter filtros pedidos; null equivale a «sin filtros». */
    public SimulacroBuilder withFilter(SimulacroFilter filter) {
        this.filter = filter == null ? SimulacroFilter.none() : filter;
        return this;
    }

    /**
     * Agrega un criterio de selección adicional a los del filtro. Todos deben cumplirse (AND).
     *
     * @param criterion estrategia a aplicar.
     */
    public SimulacroBuilder withCriterion(SelectionCriterion criterion) {
        if (criterion == null) {
            throw new IllegalArgumentException("El criterio es obligatorio");
        }
        extraCriteria.add(criterion);
        return this;
    }

    /** @param quantity cantidad de preguntas que el estudiante quiere. */
    public SimulacroBuilder withQuantity(Integer quantity) {
        this.quantity = quantity;
        return this;
    }

    /** @param timeLimit tiempo máximo para resolverlo. */
    public SimulacroBuilder withTimeLimit(Duration timeLimit) {
        this.timeLimit = timeLimit;
        return this;
    }

    /** @param createdAt momento de generación. */
    public SimulacroBuilder createdAt(Instant createdAt) {
        this.createdAt = createdAt;
        return this;
    }

    /**
     * Comprueba que todos los pasos obligatorios estén dados y sean válidos. Se puede llamar antes
     * de pedir las preguntas al Banco para no hacer esa llamada con una solicitud inválida.
     *
     * @throws IllegalArgumentException si falta algún dato o es inválido.
     */
    public void ensureComplete() {
        if (studentLogin == null || studentLogin.isBlank()) {
            throw new IllegalArgumentException("Falta el estudiante del simulacro");
        }
        if (quantity == null) {
            throw new IllegalArgumentException("Falta la cantidad de preguntas");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("La cantidad de preguntas debe ser mayor que cero");
        }
        if (timeLimit == null || timeLimit.isZero() || timeLimit.isNegative()) {
            throw new IllegalArgumentException("Falta el tiempo máximo o no es positivo");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("Falta la fecha de generación");
        }
    }

    /**
     * Construye el simulacro: filtra los candidatos con los criterios, descarta repetidos por id,
     * y sortea la cantidad pedida entre los elegibles.
     *
     * @param candidates preguntas publicadas disponibles.
     * @return el simulacro, completo y válido.
     * @throws IllegalArgumentException      si falta algún paso o es inválido.
     * @throws InsufficientQuestionsException si los elegibles no alcanzan la cantidad pedida.
     */
    public Simulacro build(Collection<ExamQuestion> candidates) {
        ensureComplete();
        if (candidates == null) {
            throw new IllegalArgumentException("Faltan las preguntas candidatas");
        }
        List<SelectionCriterion> criteria = new ArrayList<>(filter.criteria());
        criteria.addAll(extraCriteria);

        // Por id: si el Banco repitiera una pregunta, no puede entrar dos veces al simulacro
        Map<String, ExamQuestion> eligible = new LinkedHashMap<>();
        for (ExamQuestion question : candidates) {
            if (criteria.stream().allMatch(c -> c.matches(question))) {
                eligible.putIfAbsent(question.id(), question);
            }
        }
        if (eligible.size() < quantity) {
            throw new InsufficientQuestionsException(quantity, eligible.size());
        }

        List<ExamQuestion> shuffled = new ArrayList<>(eligible.values());
        Collections.shuffle(shuffled, random);
        return new Simulacro(UUID.randomUUID().toString(), studentLogin, filter,
                shuffled.subList(0, quantity), timeLimit, createdAt);
    }
}

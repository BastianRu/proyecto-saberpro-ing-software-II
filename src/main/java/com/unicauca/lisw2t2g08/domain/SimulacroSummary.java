package com.unicauca.lisw2t2g08.domain;

import java.time.Instant;

/**
 * Fila del historial de simulacros: lo justo para listar. El detalle con las preguntas se pide aparte.
 *
 * @param score       {@code null} si todavía no se calificó.
 * @param submittedAt {@code null} si todavía no se calificó.
 */
public record SimulacroSummary(String id, SimulacroStatus status, Instant createdAt, Simulacro.Filter filter,
                               int quantity, Simulacro.Score score, Instant submittedAt) { }

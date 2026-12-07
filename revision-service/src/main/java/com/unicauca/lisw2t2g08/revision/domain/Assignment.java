package com.unicauca.lisw2t2g08.revision.domain;

import java.time.Instant;

/**
 * Asignación de un revisor a una revisión (HU05.2): a quién se asignó, quién lo hizo y cuándo.
 * Es inmutable: una asignación no se edita, solo existe o no existe.
 *
 * @param reviewer   login del revisor asignado.
 * @param assignedBy login del administrador que hizo la asignación.
 * @param assignedAt instante en que se hizo.
 */
public record Assignment(String reviewer, String assignedBy, Instant assignedAt) {

    public Assignment {
        if (reviewer == null || reviewer.isBlank() || assignedBy == null || assignedBy.isBlank()
                || assignedAt == null) {
            throw new IllegalArgumentException("La asignación necesita revisor, quién la hizo y cuándo");
        }
    }
}

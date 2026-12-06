package com.unicauca.lisw2t2g08.auditoria.domain;

import java.time.Instant;

/**
 * Registro inmutable de un intento de inicio de sesión (SCRUM-62).
 *
 * @param username   login con el que se intentó entrar; en un intento fallido puede no existir.
 * @param successful true si el inicio de sesión fue correcto.
 * @param reason     causa del fallo; null cuando fue correcto.
 */
public record AccessRecord(String eventId, String username, boolean successful, String reason, Instant occurredAt) {

    public AccessRecord {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("El identificador del evento es obligatorio");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("La fecha del evento es obligatoria");
        }
        username = username == null ? "" : username;
    }
}

package com.unicauca.lisw2t2g08.auditoria.application.port.in;

import java.time.Instant;

/** Copia propia del contrato del evento de inicio de sesión que publica auth-service. */
public record LoginEventMessage(String eventId, String username, boolean successful, String reason,
                                Instant occurredAt) {
}

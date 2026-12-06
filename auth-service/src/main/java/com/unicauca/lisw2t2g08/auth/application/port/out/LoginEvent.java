package com.unicauca.lisw2t2g08.auth.application.port.out;

import java.time.Instant;

/**
 * Hecho de seguridad: un intento de inicio de sesión, correcto o fallido. Viaja por el broker hacia
 * Auditoría (SCRUM-62). Nunca lleva la contraseña.
 *
 * @param eventId    identificador único; permite al consumidor descartar entregas duplicadas.
 * @param username   login con el que se intentó entrar. En un intento fallido es lo que escribió quien
 *                   intentó (puede no existir), por eso se recorta a {@value #MAX_USERNAME} caracteres.
 * @param successful true si el inicio de sesión fue correcto.
 * @param reason     por qué falló ({@code USUARIO_INEXISTENTE}, {@code USUARIO_INACTIVO} o
 *                   {@code CONTRASENA_INCORRECTA}); null si fue correcto.
 * @param occurredAt momento del intento.
 */
public record LoginEvent(String eventId, String username, boolean successful, String reason, Instant occurredAt) {

    public static final int MAX_USERNAME = 100;

    public LoginEvent {
        if (eventId == null || eventId.isBlank()) {
            throw new IllegalArgumentException("El identificador del evento es obligatorio");
        }
        if (occurredAt == null) {
            throw new IllegalArgumentException("La fecha del evento es obligatoria");
        }
        username = username == null ? "" : username.length() > MAX_USERNAME ? username.substring(0, MAX_USERNAME) : username;
    }
}

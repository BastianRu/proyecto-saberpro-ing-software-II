package com.unicauca.lisw2t2g08.gateway.security;

import java.util.List;
import java.util.Optional;

// Roles de la aplicación tal como viajan en el realm de Keycloak (mismos nombres que los servicios).

public enum AppRole {
    ADMINISTRADOR, AUTOR_PREGUNTAS, REVISOR, DOCENTE, ESTUDIANTE;

    // El sistema asume un rol por usuario: si el realm asigna varios, gana el primero de esta lista.
    public static Optional<AppRole> from(List<String> roles) {
        for (AppRole role : values()) {
            if (roles.contains(role.name())) {
                return Optional.of(role);
            }
        }
        return Optional.empty();
    }
}

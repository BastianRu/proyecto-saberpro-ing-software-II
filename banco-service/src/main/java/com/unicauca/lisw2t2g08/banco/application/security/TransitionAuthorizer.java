package com.unicauca.lisw2t2g08.banco.application.security;

import java.util.Map;

/**
 * Patrón Strategy (GoF). Rol: Context.
 *
 * Elige la estrategia según el texto del rol. Un rol sin estrategia registrada
 * se deniega, igual que un rol nulo o desconocido.
 */
public class TransitionAuthorizer {

    private final Map<String, TransitionPermissionStrategy> strategies;

    public TransitionAuthorizer(Map<String, TransitionPermissionStrategy> strategies) {
        this.strategies = Map.copyOf(strategies);
    }

    public boolean allows(String role, String fromCode, String toCode) {
        TransitionPermissionStrategy strategy = role == null ? null : strategies.get(role);
        return strategy != null && strategy.allows(fromCode, toCode);
    }
}

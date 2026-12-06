package com.unicauca.lisw2t2g08.banco.application.security;

import java.util.Set;

/** Permisos del rol AUTOR_PREGUNTAS: envía a revisión, retira y recupera rechazadas. */
public class AuthorTransitionStrategy implements TransitionPermissionStrategy {

    private static final Set<String> ALLOWED = Set.of(
            "BORRADOR->PENDIENTE_REVISION",
            "PENDIENTE_REVISION->BORRADOR",
            "RECHAZADA->BORRADOR");

    @Override
    public boolean allows(String fromCode, String toCode) {
        return ALLOWED.contains(fromCode + "->" + toCode);
    }
}

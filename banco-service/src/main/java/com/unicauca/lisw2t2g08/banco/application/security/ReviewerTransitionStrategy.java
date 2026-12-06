package com.unicauca.lisw2t2g08.banco.application.security;

import java.util.Set;

/** Permisos del rol REVISOR: toma la revisión y emite el dictamen. */
public class ReviewerTransitionStrategy implements TransitionPermissionStrategy {

    private static final Set<String> ALLOWED = Set.of(
            "PENDIENTE_REVISION->EN_REVISION",
            "EN_REVISION->APROBADA",
            "EN_REVISION->RECHAZADA");

    @Override
    public boolean allows(String fromCode, String toCode) {
        return ALLOWED.contains(fromCode + "->" + toCode);
    }
}

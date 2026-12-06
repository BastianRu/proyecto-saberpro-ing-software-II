package com.unicauca.lisw2t2g08.banco.application.security;

import java.util.Set;

/** Permisos del rol ADMINISTRADOR: todos los cambios de la tabla de permisos. */
public class AdministratorTransitionStrategy implements TransitionPermissionStrategy {

    private static final Set<String> ALLOWED = Set.of(
            "BORRADOR->PENDIENTE_REVISION",
            "PENDIENTE_REVISION->BORRADOR",
            "RECHAZADA->BORRADOR",
            "PENDIENTE_REVISION->EN_REVISION",
            "EN_REVISION->APROBADA",
            "EN_REVISION->RECHAZADA",
            "APROBADA->PUBLICADA",
            "APROBADA->ARCHIVADA",
            "RECHAZADA->ARCHIVADA",
            "PUBLICADA->ARCHIVADA");

    @Override
    public boolean allows(String fromCode, String toCode) {
        return ALLOWED.contains(fromCode + "->" + toCode);
    }
}

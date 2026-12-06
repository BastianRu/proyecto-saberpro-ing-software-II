package com.unicauca.lisw2t2g08.banco.application.security;

/**
 * Patrón Strategy (GoF). Rol: Strategy.
 *
 * Cada rol autorizado para cambiar el estado de una pregunta implementa esta
 * interfaz con los cambios que le permite la tabla de permisos.
 */
public interface TransitionPermissionStrategy {

    /**
     * @param fromCode estado actual de la pregunta, por ejemplo "BORRADOR".
     * @param toCode   estado destino, por ejemplo "PENDIENTE_REVISION".
     * @return true si el rol puede hacer ese cambio.
     */
    boolean allows(String fromCode, String toCode);
}

package com.unicauca.lisw2t2g08.revision.application.port.out;

import java.util.Optional;

import com.unicauca.lisw2t2g08.revision.application.UserDirectoryUnavailableException;

/**
 * Puerto de salida hacia el directorio de usuarios (auth-service). Revisión no guarda usuarios: para
 * comprobar que quien se asigna existe, está activo y es REVISOR, pregunta al dueño de esos datos.
 */
public interface IUserDirectory {

    /** Lo que Revisión necesita saber de un usuario. */
    record DirectoryUser(String login, String role, boolean active) { }

    /**
     * @return el usuario con ese login, o vacío si no existe.
     * @throws UserDirectoryUnavailableException si el directorio no responde o responde algo inesperado.
     */
    Optional<DirectoryUser> find(String login);
}

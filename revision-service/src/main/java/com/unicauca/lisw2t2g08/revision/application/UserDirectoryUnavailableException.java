package com.unicauca.lisw2t2g08.revision.application;

/** El directorio de usuarios (auth-service) no respondió: la asignación no se puede validar. */
public class UserDirectoryUnavailableException extends RuntimeException {

    public UserDirectoryUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

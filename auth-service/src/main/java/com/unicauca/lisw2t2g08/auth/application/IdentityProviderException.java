package com.unicauca.lisw2t2g08.auth.application;

// El proveedor de identidad no pudo aprovisionar el usuario; el registro no se completa.

public class IdentityProviderException extends RuntimeException {

    public IdentityProviderException(String message, Throwable cause) {
        super(message, cause);
    }

    public IdentityProviderException(String message) {
        super(message);
    }
}

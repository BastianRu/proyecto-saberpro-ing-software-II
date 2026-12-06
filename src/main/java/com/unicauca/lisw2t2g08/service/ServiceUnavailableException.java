package com.unicauca.lisw2t2g08.service;

/**
 * Un microservicio no respondio (red caida, servicio apagado o tiempo agotado).
 *
 * <p>Extiende {@link IllegalStateException} a proposito: las vistas ya capturan esa
 * excepcion para mostrar el mensaje al usuario, asi que una caida del servicio se
 * presenta como un aviso y no como una excepcion sin atender en el hilo de JavaFX.
 */
public class ServiceUnavailableException extends IllegalStateException {

    public ServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}

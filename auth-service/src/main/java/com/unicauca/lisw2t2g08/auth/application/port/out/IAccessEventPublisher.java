package com.unicauca.lisw2t2g08.auth.application.port.out;

/** Puerto de salida: avisa de los inicios de sesión sin que el servicio sepa que detrás hay RabbitMQ. */
public interface IAccessEventPublisher {

    /** Publica el intento de inicio de sesión. Puede lanzar una excepción si el broker no responde. */
    void publish(LoginEvent event);
}

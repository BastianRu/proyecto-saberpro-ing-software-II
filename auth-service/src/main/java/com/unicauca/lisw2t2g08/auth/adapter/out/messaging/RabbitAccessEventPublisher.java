package com.unicauca.lisw2t2g08.auth.adapter.out.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;

import com.unicauca.lisw2t2g08.auth.application.port.out.IAccessEventPublisher;
import com.unicauca.lisw2t2g08.auth.application.port.out.LoginEvent;

/**
 * Adaptador de IAccessEventPublisher hacia RabbitMQ. Publica en el mismo exchange topic que el
 * Banco, con una clave de enrutamiento distinta según el resultado; Auditoría se enlaza con {@code auth.*}.
 */
public class RabbitAccessEventPublisher implements IAccessEventPublisher {

    public static final String EXCHANGE = "saberpro.events";
    public static final String LOGIN_SUCCEEDED_KEY = "auth.login-succeeded";
    public static final String LOGIN_FAILED_KEY = "auth.login-failed";

    private final RabbitTemplate rabbitTemplate;

    public RabbitAccessEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void publish(LoginEvent event) {
        rabbitTemplate.convertAndSend(EXCHANGE, event.successful() ? LOGIN_SUCCEEDED_KEY : LOGIN_FAILED_KEY, event);
    }
}

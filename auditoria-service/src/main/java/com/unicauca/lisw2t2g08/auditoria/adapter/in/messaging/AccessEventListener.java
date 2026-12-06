package com.unicauca.lisw2t2g08.auditoria.adapter.in.messaging;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import com.unicauca.lisw2t2g08.auditoria.application.UserAuditService;
import com.unicauca.lisw2t2g08.auditoria.application.port.in.LoginEventMessage;
import com.unicauca.lisw2t2g08.auditoria.config.AmqpConfig;

/** Consumidor de la cola de accesos: recibe los inicios de sesión de auth-service. */
@Component
public class AccessEventListener {

    private final UserAuditService service;

    public AccessEventListener(UserAuditService service) {
        this.service = service;
    }

    @RabbitListener(queues = AmqpConfig.ACCESS_QUEUE)
    public void onEvent(@Payload LoginEventMessage message) {
        service.recordLogin(message);
    }
}

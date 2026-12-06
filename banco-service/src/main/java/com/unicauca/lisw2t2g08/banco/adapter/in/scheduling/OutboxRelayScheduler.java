package com.unicauca.lisw2t2g08.banco.adapter.in.scheduling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.unicauca.lisw2t2g08.banco.application.ReliableEventPublisher;

/**
 * Disparador del reenvío: cada cierto tiempo pide al publicador que reintente los eventos
 * pendientes. Es un adaptador de entrada (lo activa el reloj, no una petición HTTP).
 */
@Component
public class OutboxRelayScheduler {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayScheduler.class);

    private final ReliableEventPublisher publisher;

    public OutboxRelayScheduler(ReliableEventPublisher publisher) {
        this.publisher = publisher;
    }

    // fixedDelay (no fixedRate): la siguiente pasada espera a que termine la anterior
    @Scheduled(fixedDelayString = "${banco.outbox.retry-interval-ms:5000}")
    public void retryPendingEvents() {
        try {
            publisher.flushPending();
        } catch (RuntimeException e) {
            // Una pasada fallida no debe matar el scheduler: se vuelve a intentar en la siguiente
            log.error("Falló la pasada de reenvío de eventos pendientes", e);
        }
    }
}

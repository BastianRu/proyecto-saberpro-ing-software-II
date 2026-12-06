package com.unicauca.lisw2t2g08.banco.application.port.out;

import java.time.Instant;

/**
 * Evento asíncrono: se creó una pregunta. Lo consumen Auditoría (y futuros servicios).
 * El eventId permite al consumidor descartar entregas duplicadas.
 */
public record QuestionCreatedEvent(String eventId, String questionId, String username, Instant occurredAt)
        implements QuestionEvent {

    @Override
    public void deliverTo(IEventPublisher publisher) {
        publisher.publish(this);
    }
}

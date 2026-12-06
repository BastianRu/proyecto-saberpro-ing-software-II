package com.unicauca.lisw2t2g08.banco.application;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.unicauca.lisw2t2g08.banco.application.port.out.IEventOutbox;
import com.unicauca.lisw2t2g08.banco.application.port.out.IEventPublisher;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionStateChangedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.StoredEvent;

/**
 * SCRUM-70: publicador con reenvío (patrón Decorator sobre {@link IEventPublisher}). Entrega el
 * evento al publicador real y, si no puede, lo guarda en una cola persistente para reintentarlo
 * después con {@link #flushPending()}.
 *
 * <p><b>Orden.</b> Mientras haya eventos esperando, los nuevos se encolan detrás en vez de
 * publicarse directo; así el broker los recibe en el mismo orden en que ocurrieron los cambios
 * (por ejemplo, {@code BORRADOR→PENDIENTE_REVISION} nunca llega después de
 * {@code PENDIENTE_REVISION→EN_REVISION}).
 *
 * <p><b>Entrega.</b> Es «al menos una vez»: si el broker acepta el evento pero el servicio cae antes
 * de retirarlo de la cola, se reenvía. Los consumidores ya descartan duplicados por {@code eventId}
 * (ADR-008), por eso es seguro.
 *
 * <p><b>Concurrencia.</b> Publicar y reenviar comparten un mismo cerrojo; sin él, un hilo podría
 * publicar un evento nuevo mientras otro reenvía uno anterior y alterar el orden.
 */
public class ReliableEventPublisher implements IEventPublisher {

    /** Cuántos pendientes se leen por pasada del reenvío. */
    public static final int BATCH_SIZE = 100;

    private static final Logger log = LoggerFactory.getLogger(ReliableEventPublisher.class);

    private final IEventPublisher broker;
    private final IEventOutbox outbox;

    public ReliableEventPublisher(IEventPublisher broker, IEventOutbox outbox) {
        this.broker = broker;
        this.outbox = outbox;
    }

    @Override
    public synchronized void publish(QuestionCreatedEvent event) {
        deliverOrQueue(event);
    }

    @Override
    public synchronized void publish(QuestionStateChangedEvent event) {
        deliverOrQueue(event);
    }

    private void deliverOrQueue(QuestionEvent event) {
        if (outbox.hasPending()) {
            outbox.enqueue(event); // hay eventos anteriores esperando: este va detrás
            return;
        }
        try {
            event.deliverTo(broker);
        } catch (RuntimeException e) {
            log.warn("El broker no aceptó el evento {}; se guarda para reenviarlo: {}", event.eventId(), e.getMessage());
            outbox.enqueue(event);
        }
    }

    /**
     * Reintenta los eventos pendientes en orden. Se detiene en el primer fallo: si el broker sigue
     * caído no tiene sentido probar los demás, y saltarse uno rompería el orden.
     *
     * @return cuántos eventos se entregaron en esta pasada.
     */
    public synchronized int flushPending() {
        int delivered = 0;
        List<StoredEvent> batch = outbox.pending(BATCH_SIZE);
        while (!batch.isEmpty()) {
            for (StoredEvent stored : batch) {
                try {
                    stored.event().deliverTo(broker);
                } catch (RuntimeException e) {
                    outbox.recordFailure(stored.id(), String.valueOf(e.getMessage()));
                    log.warn("Reenvío del evento {} fallido (intento {}): {}", stored.event().eventId(),
                            stored.attempts() + 1, e.getMessage());
                    return delivered;
                }
                outbox.markDelivered(stored.id());
                delivered++;
            }
            batch = outbox.pending(BATCH_SIZE);
        }
        if (delivered > 0) {
            log.info("Se reenviaron {} evento(s) que estaban pendientes", delivered);
        }
        return delivered;
    }
}

package com.unicauca.lisw2t2g08.banco.application.port.out;

import java.util.List;

/**
 * Puerto de salida: cola persistente de eventos que no se pudieron entregar al broker. Sobrevive
 * a un reinicio del servicio, porque el reenvío tiene que funcionar también si el proceso cae
 * mientras el broker está apagado.
 */
public interface IEventOutbox {

    /** Agrega el evento al final de la cola. */
    void enqueue(QuestionEvent event);

    /** @return true si hay al menos un evento esperando reenvío. */
    boolean hasPending();

    /** @return hasta {@code limit} eventos pendientes, del más antiguo al más reciente. */
    List<StoredEvent> pending(int limit);

    /** El evento ya se entregó: sale de la cola. */
    void markDelivered(long id);

    /** El intento falló: se cuenta y se guarda el motivo; el evento sigue en la cola. */
    void recordFailure(long id, String reason);
}

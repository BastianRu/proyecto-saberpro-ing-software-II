package com.unicauca.lisw2t2g08.banco.application.port.out;

/**
 * Evento de dominio del Banco que viaja al broker. Cada tipo sabe entregarse al publicador que
 * le corresponde (double dispatch), de modo que quien almacena y reenvía eventos pendientes no
 * necesita un {@code switch} por tipo.
 */
public interface QuestionEvent {

    /** Identificador único; los consumidores lo usan para descartar entregas duplicadas. */
    String eventId();

    /** Publica este evento mediante la sobrecarga de {@link IEventPublisher} de su tipo. */
    void deliverTo(IEventPublisher publisher);
}

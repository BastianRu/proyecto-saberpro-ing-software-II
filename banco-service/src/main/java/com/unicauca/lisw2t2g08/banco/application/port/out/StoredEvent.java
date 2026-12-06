package com.unicauca.lisw2t2g08.banco.application.port.out;

/**
 * Evento guardado a la espera de reenvío.
 *
 * @param id       posición en la cola de pendientes; el orden de reenvío es el orden de este número.
 * @param attempts cuántas veces se intentó entregar sin éxito.
 */
public record StoredEvent(long id, QuestionEvent event, int attempts) {
}

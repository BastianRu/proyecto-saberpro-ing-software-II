package com.unicauca.lisw2t2g08.banco.application;

import java.util.ArrayList;
import java.util.List;

import com.unicauca.lisw2t2g08.banco.application.port.out.IEventPublisher;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionCreatedEvent;
import com.unicauca.lisw2t2g08.banco.application.port.out.QuestionStateChangedEvent;

/** Publicador que guarda los eventos en memoria; permite simular un broker caído. Solo pruebas. */
public class RecordingEventPublisher implements IEventPublisher {

    public final List<QuestionCreatedEvent> created = new ArrayList<>();
    public final List<QuestionStateChangedEvent> stateChanged = new ArrayList<>();
    public boolean failing;
    /** Identificadores de todos los eventos entregados, en el orden en que llegaron al «broker». */
    public final List<String> deliveredIds = new ArrayList<>();

    @Override
    public void publish(QuestionCreatedEvent event) {
        if (failing) {
            throw new IllegalStateException("broker caído");
        }
        created.add(event);
        deliveredIds.add(event.eventId());
    }

    @Override
    public void publish(QuestionStateChangedEvent event) {
        if (failing) {
            throw new IllegalStateException("broker caído");
        }
        stateChanged.add(event);
        deliveredIds.add(event.eventId());
    }

    public void clear() {
        created.clear();
        stateChanged.clear();
        deliveredIds.clear();
    }
}

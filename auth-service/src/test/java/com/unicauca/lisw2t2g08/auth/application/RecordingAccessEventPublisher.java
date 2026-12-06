package com.unicauca.lisw2t2g08.auth.application;

import java.util.ArrayList;
import java.util.List;

import com.unicauca.lisw2t2g08.auth.application.port.out.IAccessEventPublisher;
import com.unicauca.lisw2t2g08.auth.application.port.out.LoginEvent;

/** Publicador de prueba: guarda los eventos en memoria y puede simular un broker caído. */
public class RecordingAccessEventPublisher implements IAccessEventPublisher {

    public final List<LoginEvent> published = new ArrayList<>();
    public RuntimeException failWith;

    @Override
    public void publish(LoginEvent event) {
        if (failWith != null) {
            throw failWith;
        }
        published.add(event);
    }
}

package com.unicauca.lisw2t2g08.domain;

import java.util.Optional;

/**
 * Sesion activa de la aplicacion, compartida por los clientes REST.
 *
 * <p>Los clientes de Banco y Revision se crean una sola vez al iniciar la aplicacion, pero el
 * token solo existe despues de iniciar sesion y cambia en cada login. Por eso no reciben el token
 * en el constructor: consultan esta referencia en cada peticion y, si cierran sesion, la peticion
 * siguiente ya no lleva credencial.
 *
 * <p>Solo se accede desde el hilo de JavaFX, asi que no necesita sincronizacion.
 */
public final class CurrentSession {

    private Session session;

    /** Registra al usuario que acaba de iniciar sesion. */
    public void set(Session session) {
        this.session = session;
    }

    /** Olvida la sesion (cierre de sesion). */
    public void clear() {
        this.session = null;
    }

    public Optional<Session> get() {
        return Optional.ofNullable(session);
    }

    /**
     * @return el token que se envia como {@code Authorization: Bearer}.
     * @throws IllegalStateException si no hay sesion iniciada.
     */
    public String requireToken() {
        if (session == null) {
            throw new IllegalStateException("No hay una sesion iniciada");
        }
        return session.getToken();
    }
}

package com.unicauca.lisw2t2g08.revision.application;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.unicauca.lisw2t2g08.revision.application.port.out.IUserDirectory;

/** Doble del directorio de usuarios: los usuarios se declaran en la prueba y puede simular una caída. Solo pruebas. */
public class FakeUserDirectory implements IUserDirectory {

    private final Map<String, DirectoryUser> users = new HashMap<>();
    public RuntimeException failWith;

    public FakeUserDirectory add(String login, String role, boolean active) {
        users.put(login, new DirectoryUser(login, role, active));
        return this;
    }

    public void clear() {
        users.clear();
        failWith = null;
    }

    @Override
    public Optional<DirectoryUser> find(String login) {
        if (failWith != null) {
            throw failWith;
        }
        return Optional.ofNullable(users.get(login));
    }
}

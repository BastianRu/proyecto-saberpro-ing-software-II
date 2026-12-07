package com.unicauca.lisw2t2g08.auth.application.port.out;

import com.unicauca.lisw2t2g08.auth.domain.Role;

// Puerto hacia el proveedor de identidad (Keycloak): el registro de un usuario debe existir allí
// para que el login emita un JWT.

public interface IIdentityProvider {

    void provision(String login, String fullName, Role role, String rawPassword);
}

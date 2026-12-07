package com.unicauca.lisw2t2g08.gateway.security;

import java.util.Optional;

// Valida el JWT emitido por Keycloak y devuelve la identidad que entienden los servicios.

public interface JwtVerifier {

    Optional<JwtPrincipal> verify(String accessToken);

    record JwtPrincipal(String login, AppRole role) { }
}

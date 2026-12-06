package com.unicauca.lisw2t2g08.simulacro.application.security;

/**
 * Usuario autenticado extraído de un token válido. El rol es texto porque este
 * servicio no comparte clases con el de Usuarios. El token se conserva para reenviarlo al Banco.
 */
public record AuthenticatedUser(String login, String role, String token) {
}

package com.unicauca.lisw2t2g08.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Une las piezas del filtro: verificador de JWT, emisor del token interno y rutas públicas.

@Configuration
public class GatewayConfig {

    @Bean
    public JwtVerifier jwtVerifier(@Value("${gateway.keycloak.issuer}") String issuer,
                                   @Value("${gateway.keycloak.jwks-uri}") String jwksUri) {
        return new KeycloakJwtVerifier(issuer, jwksUri);
    }

    @Bean
    public InternalTokenIssuer internalTokenIssuer(@Value("${gateway.token.secret}") String secret,
                                                   @Value("${gateway.token.ttl-minutes}") long ttlMinutes) {
        return new InternalTokenIssuer(secret, Duration.ofMinutes(ttlMinutes), Clock.systemUTC());
    }

    @Bean
    public TokenExchangeFilter tokenExchangeFilter(JwtVerifier verifier, InternalTokenIssuer issuer,
                                                   @Value("${gateway.public-paths}") String publicPaths) {
        List<String> paths = Arrays.stream(publicPaths.split(",")).map(String::trim).toList();
        return new TokenExchangeFilter(verifier, issuer, paths);
    }
}

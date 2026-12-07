package com.unicauca.lisw2t2g08.gateway.security;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

class TokenExchangeFilterTest {

    private static final String SECRET = "secreto-de-prueba-0123456789";

    private final AtomicReference<ServerWebExchange> reenviado = new AtomicReference<>();
    private final TokenExchangeFilter filter = new TokenExchangeFilter(
            token -> token.equals("jwt-valido")
                    ? Optional.of(new JwtVerifier.JwtPrincipal("ana", AppRole.REVISOR))
                    : Optional.empty(),
            new InternalTokenIssuer(SECRET, Duration.ofMinutes(10),
                    Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC)),
            List.of("/sso/**", "/login", "/usuarios"));

    @Test
    void cambiaElJwtPorElTokenInternoFirmado() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/preguntas/1").header("Authorization", "Bearer jwt-valido").build());

        filter.filter(exchange, this::capturar).block();

        String autorizacion = reenviado.get().getRequest().getHeaders().getFirst("Authorization");
        assertTrue(autorizacion.startsWith("Bearer "));
        String payload = new String(java.util.Base64.getUrlDecoder()
                .decode(autorizacion.substring("Bearer ".length()).split("\\.")[0]), UTF_8);
        assertEquals("ana|REVISOR|2026-12-06T10:10", payload);
    }

    @Test
    void responde401SinToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/preguntas/1"));

        filter.filter(exchange, chain -> Mono.empty()).block();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertTrue(exchange.getResponse().getBodyAsString().block().contains("Token ausente"));
        assertNull(reenviado.get());
    }

    @Test
    void dejaPasarLasRutasPublicasSinToken() {
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/login").build());

        filter.filter(exchange, this::capturar).block();

        assertEquals("/login", reenviado.get().getRequest().getURI().getPath());
        assertNull(reenviado.get().getRequest().getHeaders().getFirst("Authorization"));
    }

    private Mono<Void> capturar(ServerWebExchange exchange) {
        reenviado.set(exchange);
        return Mono.empty();
    }
}

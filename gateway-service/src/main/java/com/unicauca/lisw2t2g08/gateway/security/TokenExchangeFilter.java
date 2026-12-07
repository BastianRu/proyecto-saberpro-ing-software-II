package com.unicauca.lisw2t2g08.gateway.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

/**
 * Exige un JWT válido de Keycloak en las rutas de los servicios y lo cambia por el token interno
 * firmado antes de reenviar. Las rutas públicas (login, registro y el propio Keycloak) pasan sin tocar.
 */
public class TokenExchangeFilter implements GlobalFilter, Ordered {

    private static final String PREFIX = "Bearer ";
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    private final JwtVerifier verifier;
    private final InternalTokenIssuer issuer;
    private final List<String> publicPaths;

    public TokenExchangeFilter(JwtVerifier verifier, InternalTokenIssuer issuer, List<String> publicPaths) {
        this.verifier = verifier;
        this.issuer = issuer;
        this.publicPaths = publicPaths;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (isPublic(exchange.getRequest().getURI().getPath())) {
            return chain.filter(exchange);
        }
        String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        Optional<JwtVerifier.JwtPrincipal> principal = header != null && header.startsWith(PREFIX)
                ? verifier.verify(header.substring(PREFIX.length()).trim())
                : Optional.empty();
        if (principal.isEmpty()) {
            return reject(exchange, 401, "Token ausente, inválido o vencido");
        }
        String internal = issuer.issue(principal.get().login(), principal.get().role().name());
        ServerHttpRequest request = exchange.getRequest().mutate()
                .headers(headers -> headers.set(HttpHeaders.AUTHORIZATION, PREFIX + internal))
                .build();
        return chain.filter(exchange.mutate().request(request).build());
    }

    private boolean isPublic(String path) {
        return publicPaths.stream().anyMatch(pattern -> MATCHER.match(pattern, path));
    }

    private static Mono<Void> reject(ServerWebExchange exchange, int status, String message) {
        exchange.getResponse().setStatusCode(org.springframework.http.HttpStatus.valueOf(status));
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        DataBuffer body = exchange.getResponse().bufferFactory()
                .wrap(("{\"message\":\"" + message + "\",\"errors\":[]}").getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(body));
    }

    @Override
    public int getOrder() {
        return -1;
    }
}

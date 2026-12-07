package com.unicauca.lisw2t2g08.gateway.security;

import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Verifica el JWT de Keycloak sin librería JWT: firma RS256 con la clave pública del realm (JWKS),
 * emisor, vencimiento y rol de realm. Las claves se cachean y se refrescan si aparece un `kid` nuevo.
 */
public class KeycloakJwtVerifier implements JwtVerifier {

    private static final Duration JWKS_TTL = Duration.ofMinutes(5);

    private final String issuer;
    private final URI jwksUri;
    private final HttpClient http;
    private final ObjectMapper json = new ObjectMapper();

    private Map<String, PublicKey> keys = Map.of();
    private Instant keysFetchedAt = Instant.EPOCH;

    public KeycloakJwtVerifier(String issuer, String jwksUri) {
        this.issuer = issuer;
        this.jwksUri = URI.create(jwksUri);
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @Override
    public Optional<JwtPrincipal> verify(String accessToken) {
        try {
            String[] parts = accessToken.split("\\.");
            if (parts.length != 3) {
                return Optional.empty();
            }
            JsonNode header = json.readTree(decoder().decode(parts[0]));
            if (!"RS256".equals(header.path("alg").asText())) {
                return Optional.empty();
            }
            PublicKey key = keyFor(header.path("kid").asText());
            if (key == null || !firmaValida(key, parts)) {
                return Optional.empty();
            }
            JsonNode claims = json.readTree(decoder().decode(parts[1]));
            if (!issuer.equals(claims.path("iss").asText())
                    || claims.path("exp").asLong(0) <= Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            String login = claims.path("preferred_username").asText(claims.path("sub").asText());
            List<String> roles = new ArrayList<>();
            claims.path("realm_access").path("roles").forEach(role -> roles.add(role.asText()));
            return AppRole.from(roles).map(role -> new JwtPrincipal(login, role));
        } catch (Exception e) {
            return Optional.empty(); // token mal formado o firma inválida
        }
    }

    private boolean firmaValida(PublicKey key, String[] parts) throws Exception {
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initVerify(key);
        signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        return signature.verify(decoder().decode(parts[2]));
    }

    private synchronized PublicKey keyFor(String kid) {
        if (keys.containsKey(kid) && Instant.now().isBefore(keysFetchedAt.plus(JWKS_TTL))) {
            return keys.get(kid);
        }
        try {
            keys = fetchKeys();
            keysFetchedAt = Instant.now();
        } catch (Exception e) {
            return keys.get(kid); // si Keycloak no responde se usa lo cacheado (puede ser null)
        }
        return keys.get(kid);
    }

    private Map<String, PublicKey> fetchKeys() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(jwksUri).timeout(Duration.ofSeconds(5)).GET().build();
        HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("JWKS respondió " + response.statusCode());
        }
        Map<String, PublicKey> result = new HashMap<>();
        KeyFactory factory = KeyFactory.getInstance("RSA");
        for (JsonNode key : json.readTree(response.body()).path("keys")) {
            BigInteger modulus = new BigInteger(1, decoder().decode(key.path("n").asText()));
            BigInteger exponent = new BigInteger(1, decoder().decode(key.path("e").asText()));
            result.put(key.path("kid").asText(), factory.generatePublic(new RSAPublicKeySpec(modulus, exponent)));
        }
        return result;
    }

    private static Base64.Decoder decoder() {
        return Base64.getUrlDecoder();
    }
}

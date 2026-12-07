package com.unicauca.lisw2t2g08.gateway.security;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

// Comprueba que el token del gateway se pueda verificar con el mismo algoritmo de los servicios.

class InternalTokenIssuerTest {

    private static final String SECRET = "secreto-de-prueba-0123456789";

    @Test
    void emiteElMismoFormatoQueVerificanLosServicios() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC);
        String token = new InternalTokenIssuer(SECRET, Duration.ofMinutes(10), clock).issue("ana", "REVISOR");

        String[] parts = token.split("\\.");
        assertEquals(2, parts.length);

        String payload = new String(Base64.getUrlDecoder().decode(parts[0]), UTF_8);
        assertEquals("ana|REVISOR|2026-12-06T10:10", payload);

        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(UTF_8), "HmacSHA256"));
        String expected = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal(payload.getBytes(UTF_8)));
        assertEquals(expected, parts[1]);
    }

    @Test
    void rechazaUnSecretoDemasiadoCorto() {
        assertThrows(IllegalStateException.class, () ->
                new InternalTokenIssuer("corto", Duration.ofMinutes(10), Clock.systemUTC()));
    }
}

package com.unicauca.lisw2t2g08.simulacro.adapter.in.rest;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** Fabrica tokens firmados con el secreto de las pruebas, con el formato que emite auth-service. */
final class TestTokens {

    static final String SECRET = "secreto-de-prueba-0123456789";

    private TestTokens() {
    }

    /** @return el valor del encabezado Authorization para ese usuario, vigente las próximas 3 horas. */
    static String bearer(String login, String role) throws Exception {
        String payload = login + "|" + role + "|" + LocalDateTime.now(ZoneOffset.UTC).plusHours(3);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        Base64.Encoder enc = Base64.getUrlEncoder().withoutPadding();
        return "Bearer " + enc.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + "."
                + enc.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}

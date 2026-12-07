package com.unicauca.lisw2t2g08.gateway.security;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;

// Verifica el JWT contra un JWKS real servido por un HTTP falso (sin levantar Keycloak).

class KeycloakJwtVerifierTest {

    private static final String ISSUER = "http://keycloak:8080/realms/saberpro";
    private static final String KID = "clave-de-prueba";
    private static KeyPair keys;
    private final ObjectMapper json = new ObjectMapper();

    private HttpServer server;
    private String jwksUri;
    private KeycloakJwtVerifier verifier;

    @BeforeAll
    static void generarLlaves() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keys = generator.generateKeyPair();
    }

    @BeforeEach
    void levantarJwks() throws Exception {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/certs", exchange -> {
            byte[] body = jwks(KID).getBytes(UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        jwksUri = "http://localhost:" + server.getAddress().getPort() + "/certs";
        verifier = new KeycloakJwtVerifier(ISSUER, jwksUri);
    }

    @AfterEach
    void apagar() {
        server.stop(0);
    }

    @Test
    void aceptaUnJwtValidoYDevuelveLoginYRole() throws Exception {
        String jwt = firmar(jwt(ISSUER, Instant.now().plusSeconds(60), KID, "ana", "REVISOR"));

        var principal = verifier.verify(jwt);

        assertTrue(principal.isPresent());
        assertEquals("ana", principal.get().login());
        assertEquals(AppRole.REVISOR, principal.get().role());
    }

    @Test
    void rechazaOtroEmisor() throws Exception {
        String jwt = firmar(jwt("http://otro/realms/saberpro",
                Instant.now().plusSeconds(60), KID, "ana", "REVISOR"));
        assertTrue(verifier.verify(jwt).isEmpty());
    }

    @Test
    void rechazaUnJwtVencido() throws Exception {
        String jwt = firmar(jwt(ISSUER, Instant.now().minusSeconds(1), KID, "ana", "REVISOR"));
        assertTrue(verifier.verify(jwt).isEmpty());
    }

    @Test
    void rechazaUnaFirmaManipulada() throws Exception {
        String jwt = firmar(jwt(ISSUER, Instant.now().plusSeconds(60), KID, "ana", "REVISOR"));
        String[] parts = jwt.split("\\.");
        ObjectNode otrosClaims = json.createObjectNode()
                .put("iss", ISSUER).put("exp", Instant.now().plusSeconds(60).getEpochSecond())
                .put("preferred_username", "otro");
        ObjectNode otrosRoles = json.createObjectNode();
        otrosRoles.putArray("roles").add("ADMINISTRADOR");
        otrosClaims.set("realm_access", otrosRoles);
        String otroPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(otrosClaims.toString().getBytes(UTF_8));
        String manipulado = parts[0] + "." + otroPayload + "." + parts[2];
        assertTrue(verifier.verify(manipulado).isEmpty());
    }

    @Test
    void rechazaUnJwtSinRoleDelRealm() throws Exception {
        String jwt = firmar(jwt(ISSUER, Instant.now().plusSeconds(60), KID, "ana", "DESCONOCIDO"));
        assertTrue(verifier.verify(jwt).isEmpty());
    }

    private String jwt(String issuer, Instant expiresAt, String kid, String login, String role) {
        ObjectNode header = json.createObjectNode().put("alg", "RS256").put("typ", "JWT").put("kid", kid);
        ObjectNode claims = json.createObjectNode()
                .put("iss", issuer)
                .put("exp", expiresAt.getEpochSecond())
                .put("preferred_username", login);
        ObjectNode realmAccess = json.createObjectNode();
        realmAccess.putArray("roles").add(role);
        claims.set("realm_access", realmAccess);
        return codificar(header) + "." + codificar(claims) + "." + "firma";
    }

    private String firmar(String conFirma) throws Exception {
        String[] parts = conFirma.split("\\.");
        Signature signature = Signature.getInstance("SHA256withRSA");
        signature.initSign(keys.getPrivate());
        signature.update((parts[0] + "." + parts[1]).getBytes(UTF_8));
        return parts[0] + "." + parts[1] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(signature.sign());
    }

    private String codificar(ObjectNode node) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(node.toString().getBytes(UTF_8));
        } catch (RuntimeException e) {
            throw new IllegalStateException(e);
        }
    }

    private String jwks(String kid) {
        RSAPublicKey publicKey = (RSAPublicKey) keys.getPublic();
        ObjectNode key = json.createObjectNode()
                .put("kty", "RSA")
                .put("kid", kid)
                .put("alg", "RS256")
                .put("n", base64(publicKey.getModulus()))
                .put("e", base64(publicKey.getPublicExponent()));
        ObjectNode jwks = json.createObjectNode();
        jwks.putArray("keys").add(key);
        return jwks.toString();
    }

    private static String base64(BigInteger number) {
        byte[] bytes = number.toByteArray();
        // BigInteger antepone un 0x00 cuando el bit alto está encendido; se descarta para el JWKS.
        int offset = bytes[0] == 0 && bytes.length > 1 ? 1 : 0;
        byte[] unsigned = new byte[bytes.length - offset];
        System.arraycopy(bytes, offset, unsigned, 0, unsigned.length);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(unsigned);
    }
}

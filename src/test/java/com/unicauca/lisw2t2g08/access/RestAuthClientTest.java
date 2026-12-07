package com.unicauca.lisw2t2g08.access;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.AuthServiceUnavailableException;
import com.unicauca.lisw2t2g08.service.AuthenticationException;
import com.unicauca.lisw2t2g08.service.InvalidPasswordException;
import com.unicauca.lisw2t2g08.service.UserAlreadyExistsException;

/**
 * Pruebas de RestAuthClient contra un servidor HTTP falso del JDK que imita
 * el contrato del servicio de autenticacion (sin levantar el servicio real).
 */
class RestAuthClientTest {

    private HttpServer server;
    private RestAuthClient client;
    private static final String TOKEN_PATH = "/sso/realms/saberpro/protocol/openid-connect/token";
    private final AtomicReference<String> lastBody = new AtomicReference<>();

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.start();
        client = new RestAuthClient("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void loginExitosoDevuelveLaSesionConElJwtYElRolDelRealm() {
        respond(TOKEN_PATH, 200, "{\"access_token\":\"" + jwt(
                "{\"preferred_username\":\"ana\",\"realm_access\":{\"roles\":[\"REVISOR\"]}}") + "\"}");

        Session session = client.login("ana", "Clave123!");

        assertEquals("ana", session.getLogin());
        assertEquals(Role.REVISOR, session.getRole());
        assertTrue(session.getToken().split("\\.").length == 3);
        assertTrue(lastBody.get().contains("grant_type=password"));
        assertTrue(lastBody.get().contains("client_id=saberpro-cli"));
        assertTrue(lastBody.get().contains("username=ana"));
    }

    @Test
    void login401SeConvierteEnAuthenticationException() {
        respond(TOKEN_PATH, 401, "{\"error\":\"invalid_grant\"}");

        AuthenticationException e = assertThrows(AuthenticationException.class,
                () -> client.login("ana", "mala"));
        assertEquals("Usuario o contraseña incorrectos", e.getMessage());
    }

    @Test
    void unTokenSinRolDelSistemaSeRechaza() {
        respond(TOKEN_PATH, 200, "{\"access_token\":\"" + jwt(
                "{\"preferred_username\":\"ana\",\"realm_access\":{\"roles\":[\"OTRO\"]}}") + "\"}");

        assertThrows(AuthenticationException.class, () -> client.login("ana", "Clave123!"));
    }

    private static String jwt(String payloadJson) {
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString("{\"alg\":\"RS256\",\"typ\":\"JWT\"}".getBytes(UTF_8))
                + "." + encoder.encodeToString(payloadJson.getBytes(UTF_8)) + ".firma";
    }

    @Test
    void registroExitosoEnviaElRolComoTexto() {
        respond("/usuarios", 201, "{\"id\":1,\"login\":\"ana\"}");

        client.register("ana", "Ana Ruiz", Role.DOCENTE, "Clave123!");

        assertTrue(lastBody.get().contains("\"role\":\"DOCENTE\""));
    }

    @Test
    void registro409SeConvierteEnUserAlreadyExists() {
        respond("/usuarios", 409, "{\"message\":\"Ya existe un usuario con el login: ana\",\"errors\":[]}");

        assertThrows(UserAlreadyExistsException.class,
                () -> client.register("ana", "Ana", Role.DOCENTE, "Clave123!"));
    }

    @Test
    void registro400ConErroresSeConvierteEnInvalidPassword() {
        respond("/usuarios", 400, "{\"message\":\"x\",\"errors\":[\"Falta un dígito\",\"Falta una mayúscula\"]}");

        InvalidPasswordException e = assertThrows(InvalidPasswordException.class,
                () -> client.register("ana", "Ana", Role.DOCENTE, "abc"));
        assertEquals(2, e.getErrors().size());
    }

    @Test
    void servicioCaidoLanzaAuthServiceUnavailable() {
        server.stop(0);
        assertThrows(AuthServiceUnavailableException.class, () -> client.login("ana", "Clave123!"));
    }

    @Test
    void losRevisoresSonLosUsuariosActivosConRolRevisorEnOrdenAlfabetico() {
        respond("/usuarios", 200, "[{\"login\":\"carla\",\"role\":\"REVISOR\",\"status\":\"ACTIVO\"},"
                + "{\"login\":\"doc\",\"role\":\"DOCENTE\",\"status\":\"ACTIVO\"},"
                + "{\"login\":\"beto\",\"role\":\"REVISOR\",\"status\":\"ACTIVO\"},"
                + "{\"login\":\"dormido\",\"role\":\"REVISOR\",\"status\":\"INACTIVO\"}]");

        assertEquals(java.util.List.of("beto", "carla"), client.reviewerLogins());
    }

    @Test
    void siElListadoFallaSeAvisa() {
        respond("/usuarios", 500, "{}");

        assertThrows(IllegalStateException.class, () -> client.reviewerLogins());
    }
}


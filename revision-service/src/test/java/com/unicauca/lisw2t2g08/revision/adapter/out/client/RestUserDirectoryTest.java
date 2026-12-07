package com.unicauca.lisw2t2g08.revision.adapter.out.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import com.unicauca.lisw2t2g08.revision.application.UserDirectoryUnavailableException;
import com.unicauca.lisw2t2g08.revision.application.port.out.IUserDirectory.DirectoryUser;

/** RestUserDirectory contra un servidor HTTP falso del JDK que imita {@code GET /usuarios} de auth-service. */
class RestUserDirectoryTest {

    private static final String USERS = "[{\"id\":1,\"login\":\"beto\",\"fullName\":\"Beto\",\"role\":\"REVISOR\",\"status\":\"ACTIVO\"},"
            + "{\"id\":2,\"login\":\"doc\",\"fullName\":\"Doc\",\"role\":\"DOCENTE\",\"status\":\"ACTIVO\"},"
            + "{\"id\":3,\"login\":\"dormido\",\"fullName\":\"D\",\"role\":\"REVISOR\",\"status\":\"INACTIVO\"}]";

    private HttpServer server;
    private RestUserDirectory directory;
    private final AtomicReference<String> path = new AtomicReference<>();

    private void respond(int status, String body) {
        server.createContext("/usuarios", exchange -> {
            path.set(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath());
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
        directory = new RestUserDirectory("http://localhost:" + server.getAddress().getPort());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void consultaElListadoDeUsuariosDeAuth() {
        respond(200, USERS);

        directory.find("beto");

        assertEquals("GET /usuarios", path.get());
    }

    @Test
    void encuentraAlUsuarioConSuRolYSuEstado() {
        respond(200, USERS);

        assertEquals(Optional.of(new DirectoryUser("beto", "REVISOR", true)), directory.find("beto"));
        assertEquals("DOCENTE", directory.find("doc").orElseThrow().role());
        assertFalse(directory.find("dormido").orElseThrow().active());
    }

    @Test
    void unLoginQueNoExisteEsVacio() {
        respond(200, USERS);

        assertTrue(directory.find("fantasma").isEmpty());
    }

    @Test
    void unaRespuestaDeErrorEsServicioNoDisponible() {
        respond(500, "{}");

        assertThrows(UserDirectoryUnavailableException.class, () -> directory.find("beto"));
    }

    @Test
    void unaRespuestaIlegibleEsServicioNoDisponible() {
        respond(200, "esto no es json");

        assertThrows(UserDirectoryUnavailableException.class, () -> directory.find("beto"));
    }

    @Test
    void siElServicioEstaCaidoEsServicioNoDisponible() {
        server.stop(0);

        assertThrows(UserDirectoryUnavailableException.class, () -> directory.find("beto"));
    }
}

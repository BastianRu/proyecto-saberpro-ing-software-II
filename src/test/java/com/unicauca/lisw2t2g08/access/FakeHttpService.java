package com.unicauca.lisw2t2g08.access;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpServer;

/**
 * Servidor HTTP falso del JDK que imita un microservicio: responde con lo que se le programa y
 * registra cada peticion recibida (metodo, ruta con consulta, cabecera Authorization y cuerpo)
 * para que las pruebas comprueben tambien lo que el cliente envia.
 */
final class FakeHttpService implements AutoCloseable {

    /** Peticion tal como llego al servidor. */
    record Request(String method, String pathAndQuery, String authorization, String body) { }

    private record Reply(int status, String body) { }

    private final HttpServer server;
    private final Map<String, Reply> replies = new HashMap<>();
    private final List<Request> requests = Collections.synchronizedList(new ArrayList<>());

    FakeHttpService() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String target = exchange.getRequestURI().getRawPath()
                    + (exchange.getRequestURI().getRawQuery() == null ? "" : "?" + exchange.getRequestURI().getRawQuery());
            requests.add(new Request(exchange.getRequestMethod(), target,
                    exchange.getRequestHeaders().getFirst("Authorization"), body));
            Reply reply = replies.getOrDefault(exchange.getRequestMethod() + " " + target,
                    new Reply(404, "{\"message\":\"sin respuesta programada\"}"));
            byte[] bytes = reply.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(reply.status(), bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
    }

    /** Programa la respuesta a {@code metodo ruta?consulta}, tal como la veria el servidor. */
    FakeHttpService reply(String method, String pathAndQuery, int status, String body) {
        replies.put(method + " " + pathAndQuery, new Reply(status, body));
        return this;
    }

    String url() {
        return "http://localhost:" + server.getAddress().getPort();
    }

    List<Request> requests() {
        return List.copyOf(requests);
    }

    Request last() {
        return requests.get(requests.size() - 1);
    }

    @Override
    public void close() {
        server.stop(0);
    }
}

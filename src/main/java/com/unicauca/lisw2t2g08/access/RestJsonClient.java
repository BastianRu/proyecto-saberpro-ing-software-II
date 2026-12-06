package com.unicauca.lisw2t2g08.access;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.unicauca.lisw2t2g08.domain.CurrentSession;
import com.unicauca.lisw2t2g08.service.ServiceUnavailableException;
import com.unicauca.lisw2t2g08.service.ValidationException;

/**
 * Cliente HTTP + JSON comun a los adaptadores de los microservicios (Banco, Revision y Auditoria).
 *
 * <p>Concentra lo que se repetiria en cada adaptador: enviar la peticion con el token de la sesion
 * activa, interpretar el cuerpo como JSON y traducir los codigos de error HTTP a las excepciones que
 * ya entiende la interfaz grafica. Los adaptadores solo conocen rutas y formas de mensaje.
 *
 * <p>Los servicios responden los errores como {@code {"message": "...", "errors": [...]}}.
 */
final class RestJsonClient {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    /** Respuesta ya interpretada: codigo HTTP y cuerpo JSON (vacio si no habia cuerpo). */
    record Response(int status, JsonNode body) {
        boolean is(int expected) {
            return status == expected;
        }
    }

    private final String baseUrl;
    private final String serviceName;
    private final CurrentSession session;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    /**
     * @param baseUrl     direccion del servicio, por ejemplo {@code http://localhost:8082}.
     * @param serviceName nombre que se muestra al usuario si el servicio no responde.
     * @param session     sesion de la que se toma el token en cada peticion.
     */
    RestJsonClient(String baseUrl, String serviceName, CurrentSession session) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.serviceName = serviceName;
        this.session = session;
    }

    ObjectNode newObject() {
        return json.createObjectNode();
    }

    Response get(String path) {
        return send("GET", path, null);
    }

    Response post(String path, JsonNode body) {
        return send("POST", path, body);
    }

    Response put(String path, JsonNode body) {
        return send("PUT", path, body);
    }

    Response patch(String path, JsonNode body) {
        return send("PATCH", path, body);
    }

    private Response send(String method, String path, JsonNode body) {
        try {
            HttpRequest.BodyPublisher publisher = body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body));
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(TIMEOUT)
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + session.requireToken())
                    .method(method, publisher)
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            return new Response(response.statusCode(), parse(response.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException("Se interrumpio la conexion con " + serviceName, e);
        } catch (IOException e) {
            throw new ServiceUnavailableException(
                    "No se pudo contactar " + serviceName + " en " + baseUrl, e);
        }
    }

    private JsonNode parse(String body) {
        try {
            return body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
        } catch (IOException e) {
            return json.createObjectNode(); // cuerpo que no es JSON: se trata como respuesta sin detalle
        }
    }

    /**
     * Traduce una respuesta de error a la excepcion que corresponde. El mensaje es el que envio el
     * servicio, para que el usuario vea la misma explicacion que veria un cliente REST.
     *
     * <ul>
     *   <li>400: {@link IllegalArgumentException} (solicitud mal formada)</li>
     *   <li>422: {@link ValidationException} con la lista de errores de validacion</li>
     *   <li>401: sesion vencida o invalida (el token expira)</li>
     *   <li>403, 404, 409 y el resto: {@link IllegalStateException} con el mensaje del servicio</li>
     *   <li>503: el servicio depende de otro que no responde</li>
     * </ul>
     */
    RuntimeException errorFor(Response response) {
        String message = response.body().path("message").asText("");
        return switch (response.status()) {
            case 400 -> new IllegalArgumentException(orElse(message, "Solicitud invalida"));
            case 401 -> new IllegalStateException("La sesion vencio o no es valida; inicia sesion de nuevo");
            case 422 -> {
                List<String> errors = new ArrayList<>();
                response.body().path("errors").forEach(e -> errors.add(e.asText()));
                yield errors.isEmpty()
                        ? new IllegalArgumentException(orElse(message, "Solicitud invalida"))
                        : new ValidationException(errors);
            }
            case 503 -> new ServiceUnavailableException(orElse(message, serviceName + " no esta disponible"), null);
            case 403, 404, 409 -> new IllegalStateException(orElse(message, "Operacion rechazada por " + serviceName));
            default -> new IllegalStateException(
                    "Respuesta inesperada de " + serviceName + " (HTTP " + response.status() + ")");
        };
    }

    private static String orElse(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

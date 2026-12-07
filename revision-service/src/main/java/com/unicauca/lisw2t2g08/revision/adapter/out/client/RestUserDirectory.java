package com.unicauca.lisw2t2g08.revision.adapter.out.client;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.revision.application.UserDirectoryUnavailableException;
import com.unicauca.lisw2t2g08.revision.application.port.out.IUserDirectory;

/** Implementación de IUserDirectory sobre {@code GET /usuarios} de auth-service (HTTP y Jackson). */
public class RestUserDirectory implements IUserDirectory {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final String baseUrl;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    public RestUserDirectory(String baseUrl) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public Optional<DirectoryUser> find(String login) {
        HttpResponse<String> response;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/usuarios"))
                    .timeout(TIMEOUT).GET().build();
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UserDirectoryUnavailableException("Se interrumpió la conexión con el servicio de usuarios", e);
        } catch (IOException e) {
            throw new UserDirectoryUnavailableException("No se pudo contactar el servicio de usuarios en " + baseUrl, e);
        }
        if (response.statusCode() != 200) {
            throw new UserDirectoryUnavailableException(
                    "Respuesta inesperada del servicio de usuarios (HTTP " + response.statusCode() + ")", null);
        }
        try {
            for (JsonNode user : json.readTree(response.body())) {
                if (login.equals(user.path("login").asText())) {
                    return Optional.of(new DirectoryUser(login, user.path("role").asText(),
                            "ACTIVO".equals(user.path("status").asText())));
                }
            }
            return Optional.empty();
        } catch (IOException e) {
            throw new UserDirectoryUnavailableException("El servicio de usuarios respondió algo ilegible", e);
        }
    }
}

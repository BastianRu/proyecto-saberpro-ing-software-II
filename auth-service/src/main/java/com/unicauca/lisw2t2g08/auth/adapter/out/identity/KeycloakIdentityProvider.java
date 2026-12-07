package com.unicauca.lisw2t2g08.auth.adapter.out.identity;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.unicauca.lisw2t2g08.auth.application.IdentityProviderException;
import com.unicauca.lisw2t2g08.auth.application.port.out.IIdentityProvider;
import com.unicauca.lisw2t2g08.auth.domain.Role;

// Crea o actualiza el usuario en Keycloak con la API de administración (cliente de servicio
// "auth-service" con rol manage-users). Así el login por Keycloak acepta a quien se registre aquí.

public class KeycloakIdentityProvider implements IIdentityProvider {

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final String baseUrl;
    private final String realm;
    private final String clientId;
    private final String clientSecret;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final ObjectMapper json = new ObjectMapper();

    public KeycloakIdentityProvider(String baseUrl, String realm, String clientId, String clientSecret) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.realm = realm;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    @Override
    public void provision(String login, String fullName, Role role, String rawPassword) {
        String token = adminToken();
        String userId = findUser(token, login).orElseGet(() -> createUser(token, login));
        // El perfil de Keycloak 26 exige nombre, apellido y correo: sin ellos el login responde
        // "Account is not fully set up". Por eso se completa siempre, también al actualizar.
        updateProfile(token, userId, login, fullName);
        resetPassword(token, userId, rawPassword);
        assignRole(token, userId, role);
    }

    private String adminToken() {
        String form = "grant_type=client_credentials"
                + "&client_id=" + encode(clientId)
                + "&client_secret=" + encode(clientSecret);
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create(baseUrl + "/realms/" + realm + "/protocol/openid-connect/token"))
                .timeout(TIMEOUT)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        JsonNode response = expect(execute(request), 200, "autenticarse contra Keycloak");
        String token = response.path("access_token").asText();
        if (token.isBlank()) {
            throw new IdentityProviderException("Keycloak no devolvió un token de administración");
        }
        return token;
    }

    private Optional<String> findUser(String token, String login) {
        HttpRequest request = authorized("/admin/realms/" + realm + "/users?exact=true&username="
                + encode(login), token).GET().build();
        JsonNode users = expect(execute(request), 200, "buscar el usuario en Keycloak");
        return users.isArray() && !users.isEmpty()
                ? Optional.of(users.get(0).path("id").asText())
                : Optional.empty();
    }

    private String createUser(String token, String login) {
        var body = json.createObjectNode()
                .put("username", login)
                .put("enabled", true);
        HttpRequest request = authorized("/admin/realms/" + realm + "/users", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        HttpResponse<String> response = execute(request);
        expect(response, 201, "crear el usuario en Keycloak");
        // La API de Keycloak devuelve el id en la cabecera Location
        String location = response.headers().firstValue("Location")
                .orElseThrow(() -> new IdentityProviderException(
                        "Keycloak creó el usuario sin devolver su ubicación"));
        return location.substring(location.lastIndexOf('/') + 1);
    }

    private void updateProfile(String token, String userId, String login, String fullName) {
        String[] name = fullName == null ? new String[0] : fullName.trim().split("\\s+", 2);
        var body = json.createObjectNode()
                .put("firstName", name.length > 0 && !name[0].isBlank() ? name[0] : login)
                .put("lastName", name.length > 1 ? name[1] : "Usuario")
                // El registro solo pide login, nombre y rol: el correo se deriva para cumplir el perfil.
                .put("email", login.replaceAll("[^A-Za-z0-9._-]", "_") + "@saberpro.local")
                .put("emailVerified", true);
        HttpRequest request = authorized("/admin/realms/" + realm + "/users/" + userId, token)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        expect(execute(request), 204, "actualizar el perfil en Keycloak");
    }

    private void resetPassword(String token, String userId, String rawPassword) {
        var body = json.createObjectNode()
                .put("type", "password")
                .put("value", rawPassword)
                .put("temporary", false);
        HttpRequest request = authorized("/admin/realms/" + realm + "/users/" + userId + "/reset-password", token)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        expect(execute(request), 204, "definir la contraseña en Keycloak");
    }

    private void assignRole(String token, String userId, Role role) {
        JsonNode roleJson = expect(execute(authorized(
                "/admin/realms/" + realm + "/roles/" + role.name(), token).GET().build()),
                200, "leer el rol de Keycloak");
        ArrayNode roles = json.createArrayNode().add(json.createObjectNode()
                .put("id", roleJson.path("id").asText())
                .put("name", role.name()));
        HttpRequest request = authorized("/admin/realms/" + realm + "/users/" + userId + "/role-mappings/realm", token)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(roles.toString()))
                .build();
        expect(execute(request), 204, "asignar el rol en Keycloak");
    }

    private HttpRequest.Builder authorized(String path, String token) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(TIMEOUT)
                .header("Authorization", "Bearer " + token);
    }

    private HttpResponse<String> execute(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IdentityProviderException("Se interrumpió la conexión con Keycloak", e);
        } catch (IOException e) {
            throw new IdentityProviderException("No se pudo contactar Keycloak en " + baseUrl, e);
        }
    }

    private static JsonNode expect(HttpResponse<String> response, int status, String action) {
        if (response.statusCode() != status) {
            throw new IdentityProviderException(
                    "Keycloak rechazó " + action + " (HTTP " + response.statusCode() + ")");
        }
        try {
            return response.body() == null || response.body().isBlank()
                    ? new ObjectMapper().createObjectNode()
                    : new ObjectMapper().readTree(response.body());
        } catch (IOException e) {
            throw new IdentityProviderException("Keycloak devolvió una respuesta ilegible", e);
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}

package com.unicauca.lisw2t2g08.access;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.unicauca.lisw2t2g08.domain.Role;
import com.unicauca.lisw2t2g08.domain.Session;
import com.unicauca.lisw2t2g08.service.AuthServiceUnavailableException;
import com.unicauca.lisw2t2g08.service.AuthenticationException;
import com.unicauca.lisw2t2g08.service.IAuthClient;
import com.unicauca.lisw2t2g08.service.IReviewerDirectory;
import com.unicauca.lisw2t2g08.service.InvalidPasswordException;
import com.unicauca.lisw2t2g08.service.UserAlreadyExistsException;


// Implementacion de IAuthClient que consume la API REST del servicio de autenticacion.
// Es la unica clase del cliente que sabe de HTTP y JSON para usuarios.


public class RestAuthClient implements IAuthClient, IReviewerDirectory {

  private static final Duration TIMEOUT = Duration.ofSeconds(5);
  // Keycloak se publica por el gateway bajo /sso (ADR-023); el cliente nunca habla con los servicios directo.
  private static final String TOKEN_PATH = "/sso/realms/saberpro/protocol/openid-connect/token";
  private static final String CLIENT_ID = "saberpro-cli";

  private final String baseUrl;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
  private final ObjectMapper json = new ObjectMapper();

  public RestAuthClient(String baseUrl) {
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
  }


  @Override
  public void register(String login, String fullName, Role role, String rawPassword) {
    Map<String, String> body = new java.util.HashMap<>();
    body.put("login", login);
    body.put("fullName", fullName);
    body.put("role", role.name());
    body.put("password", rawPassword);

    HttpResponse<String> response = post("/usuarios", body);
    JsonNode payload = parse(response.body());

    switch (response.statusCode()) {
      case 201 -> { }
      case 409 -> throw new UserAlreadyExistsException(payload.path("message").asText());
      case 400 -> {
        List<String> errors = new ArrayList<>();
        payload.path("errors").forEach(e -> errors.add(e.asText()));
        if (errors.isEmpty()) {
          throw new IllegalArgumentException(payload.path("message").asText("Solicitud inválida"));
        }
        throw new InvalidPasswordException(errors);
      }
      default -> throw unexpected(response);
    }
  }


  // Login OIDC contra Keycloak (concesion de contrasena): el token de acceso es el JWT que
  // el gateway cambia por el token interno antes de llegar a los servicios.
  @Override
  public Session login(String login, String rawPassword) {
    String form = "grant_type=password&client_id=" + encode(CLIENT_ID)
            + "&username=" + encode(login) + "&password=" + encode(rawPassword);

    HttpResponse<String> response = postForm(TOKEN_PATH, form);

    return switch (response.statusCode()) {
      case 200 -> sessionFrom(parse(response.body()).path("access_token").asText());
      case 400, 401 -> throw new AuthenticationException("Usuario o contraseña incorrectos");
      default -> throw unexpected(response);
    };
  }

  private Session sessionFrom(String accessToken) {
    JsonNode claims = claims(accessToken);
    String login = claims.path("preferred_username").asText(claims.path("sub").asText());
    List<String> roles = new ArrayList<>();
    claims.path("realm_access").path("roles").forEach(role -> roles.add(role.asText()));
    for (Role role : Role.values()) {
      if (roles.contains(role.name())) {
        return new Session(login, role, accessToken);
      }
    }
    throw new AuthenticationException("El usuario no tiene un rol del sistema asignado");
  }

  // El JWT viene firmado por Keycloak: aqui solo se lee su contenido, no se valida (lo hace el gateway).
  private JsonNode claims(String accessToken) {
    try {
      String[] parts = accessToken.split("\\.");
      if (parts.length != 3) {
        throw new AuthenticationException("Keycloak devolvió un token con formato inesperado");
      }
      return json.readTree(Base64.getUrlDecoder().decode(parts[1]));
    } catch (IOException e) {
      throw new AuthenticationException("Keycloak devolvió un token ilegible");
    }
  }


  // GET /usuarios es el listado de usuarios de auth-service; de el se toman los revisores activos
  @Override
  public List<String> reviewerLogins() {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/usuarios")).timeout(TIMEOUT).GET().build();
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        throw unexpected(response);
      }
      List<String> logins = new ArrayList<>();
      parse(response.body()).forEach(user -> {
        if ("REVISOR".equals(user.path("role").asText()) && "ACTIVO".equals(user.path("status").asText())) {
          logins.add(user.path("login").asText());
        }
      });
      java.util.Collections.sort(logins);
      return logins;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AuthServiceUnavailableException("Se interrumpió la conexión con el servicio de autenticación", e);
    } catch (IOException e) {
      throw new AuthServiceUnavailableException(
              "No se pudo contactar el servicio de autenticación en " + baseUrl, e);
    }
  }

  private HttpResponse<String> postForm(String path, String form) {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
              .timeout(TIMEOUT)
              .header("Content-Type", "application/x-www-form-urlencoded")
              .POST(HttpRequest.BodyPublishers.ofString(form))
              .build();
      return http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AuthServiceUnavailableException("Se interrumpió la conexión con el servicio de autenticación", e);
    } catch (IOException e) {
      throw new AuthServiceUnavailableException(
              "No se pudo contactar el servicio de autenticación en " + baseUrl, e);
    }
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }

  private HttpResponse<String> post(String path, Map<String, String> body) {
    try {
      HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path))
              .timeout(TIMEOUT)
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)))
              .build();
      return http.send(request, HttpResponse.BodyHandlers.ofString());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AuthServiceUnavailableException("Se interrumpió la conexión con el servicio de autenticación", e);
    } catch (IOException e) {
      throw new AuthServiceUnavailableException(
              "No se pudo contactar el servicio de autenticación en " + baseUrl, e);
    }
  }

  private JsonNode parse(String body) {
    try {
      return body == null || body.isBlank() ? json.createObjectNode() : json.readTree(body);
    } catch (IOException e) {
      return json.createObjectNode(); // respuesta no JSON: se trata como error inesperado
    }
  }

  private static IllegalStateException unexpected(HttpResponse<String> response) {
    return new IllegalStateException(
            "Respuesta inesperada del servicio de autenticación (HTTP " + response.statusCode() + ")");
  }
}

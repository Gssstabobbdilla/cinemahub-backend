package com.cinemahub.cinemahub.lambda.auth;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminAddUserToGroupRequest;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class SincronizarUsuarioHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final CognitoIdentityProviderClient COGNITO = CognitoIdentityProviderClient.create();
  private static final int PASSWORD_HASH_ITERATIONS = 310_000;

  @Override
  public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    String routeKey = event == null ? null : String.valueOf(event.get("routeKey"));
    if ("GET /users".equals(routeKey)) {
      return new ConsultarUsuariosAdminHandler().handleRequest(event, context);
    }
    if ("GET /roles".equals(routeKey)) {
      return new ConsultarRolesAdminHandler().handleRequest(event, context);
    }
    if ("GET /users/{userId}/roles".equals(routeKey)) {
      return new ConsultarRolesUsuarioAdminHandler().handleRequest(event, context);
    }

    Map<?, ?> claims = jwtClaims(event);
    String email = CognitoClaims.verifiedEmail(claims);
    if (email == null || email.length() > 150) {
      return error(403, "Forbidden", "Se requiere un correo verificado en Cognito");
    }

    String username = claim(claims, "cognito:username");
    String poolId = System.getenv("COGNITO_USER_POOL_ID");
    if (username == null || username.isBlank() || poolId == null || poolId.isBlank()) {
      return error(500, "Internal Server Error", "No se pudo resolver la identidad de Cognito");
    }

    try (Connection connection = DatabaseConnection.open()) {
      UserRecord user = findUser(connection, email);
      if (user == null) {
        String firstName = claim(claims, "given_name");
        String lastName = claim(claims, "family_name");
        if (!validName(firstName) || !validName(lastName)) {
          return error(400, "Bad Request", "Cognito debe proporcionar nombre y apellido");
        }
        user = insertUser(connection, firstName.trim(), lastName.trim(), email.trim().toLowerCase(Locale.ROOT));
        if (user == null) user = findUser(connection, email);
      }

      if (user == null) {
        return error(409, "Conflict", "No se pudo vincular la cuenta con un usuario de CinemaHub");
      }
      if (!"ACTIVE".equals(user.status())) {
        return error(403, "Forbidden", "La cuenta de CinemaHub no está activa");
      }

      COGNITO.adminAddUserToGroup(AdminAddUserToGroupRequest.builder()
          .userPoolId(poolId)
          .username(username)
          .groupName("USER")
          .build());

      return response(200, JSON.writeValueAsString(user.toResponse(CognitoClaims.isAdmin(event))));
    } catch (Exception e) {
      context.getLogger().log("Error sincronizando identidad de Cognito: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo sincronizar la cuenta");
    }
  }

  private UserRecord findUser(Connection connection, String email) throws SQLException {
    String sql = """
        SELECT id, first_name, last_name, email, status
        FROM users
        WHERE lower(email) = lower(?)
        ORDER BY id
        LIMIT 2
        """;
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, email.trim());
      statement.setQueryTimeout(10);
      try (ResultSet rows = statement.executeQuery()) {
        if (!rows.next()) return null;
        UserRecord user = new UserRecord(rows.getLong("id"), rows.getString("first_name"),
            rows.getString("last_name"), rows.getString("email"), rows.getString("status"));
        if (rows.next()) throw new SQLException("Email ambiguo: existen varios usuarios con el mismo correo");
        return user;
      }
    }
  }

  private UserRecord insertUser(Connection connection, String firstName, String lastName, String email)
      throws Exception {
    String sql = """
        INSERT INTO users (first_name, last_name, email, password)
        VALUES (?, ?, ?, ?)
        ON CONFLICT (email) DO NOTHING
        RETURNING id, first_name, last_name, email, status
        """;
    try (PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setString(1, firstName);
      statement.setString(2, lastName);
      statement.setString(3, email);
      statement.setString(4, unusablePasswordHash());
      statement.setQueryTimeout(10);
      try (ResultSet row = statement.executeQuery()) {
        if (!row.next()) return null;
        return new UserRecord(row.getLong("id"), row.getString("first_name"),
            row.getString("last_name"), row.getString("email"), row.getString("status"));
      }
    }
  }

  private String unusablePasswordHash() throws Exception {
    byte[] randomSecret = new byte[32];
    byte[] salt = new byte[16];
    RANDOM.nextBytes(randomSecret);
    RANDOM.nextBytes(salt);
    char[] secretChars = Base64.getEncoder().encodeToString(randomSecret).toCharArray();
    PBEKeySpec spec = new PBEKeySpec(secretChars, salt, PASSWORD_HASH_ITERATIONS, 256);
    try {
      byte[] derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
          .generateSecret(spec).getEncoded();
      return "$cognito$pbkdf2-sha256$" + PASSWORD_HASH_ITERATIONS + "$"
          + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
          + Base64.getEncoder().withoutPadding().encodeToString(derived);
    } finally {
      spec.clearPassword();
      java.util.Arrays.fill(secretChars, '\0');
      java.util.Arrays.fill(randomSecret, (byte) 0);
    }
  }

  private boolean validName(String value) {
    return value != null && !value.isBlank() && value.trim().length() <= 100;
  }

  private Map<?, ?> jwtClaims(Map<String, Object> event) {
    Object context = event.get("requestContext");
    if (!(context instanceof Map<?, ?> requestContext)) return null;
    Object authorizer = requestContext.get("authorizer");
    if (!(authorizer instanceof Map<?, ?> auth)) return null;
    Object jwt = auth.get("jwt");
    if (!(jwt instanceof Map<?, ?> jwtContext)) return null;
    Object claims = jwtContext.get("claims");
    return claims instanceof Map<?, ?> values ? values : null;
  }

  private String claim(Map<?, ?> claims, String name) {
    Object value = claims == null ? null : claims.get(name);
    return value == null ? null : value.toString();
  }

  private static Map<String, Object> error(int status, String type, String message) {
    try {
      return response(status, JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(),
          "status", status, "error", type, "message", message)));
    } catch (Exception ignored) {
      return response(500, "{\"status\":500}");
    }
  }

  private static Map<String, Object> response(int status, String body) {
    return Map.of("statusCode", status,
        "headers", Map.of("content-type", "application/json; charset=utf-8"),
        "isBase64Encoded", false, "body", body);
  }

  private record UserRecord(long id, String firstName, String lastName, String email, String status) {
    Map<String, Object> toResponse(boolean admin) {
      List<String> roles = new ArrayList<>();
      roles.add("ROLE_USER");
      if (admin) roles.add("ROLE_ADMIN");
      Map<String, Object> result = new HashMap<>();
      result.put("userId", id);
      result.put("firstName", firstName);
      result.put("lastName", lastName);
      result.put("email", email);
      result.put("roles", roles);
      return result;
    }
  }
}

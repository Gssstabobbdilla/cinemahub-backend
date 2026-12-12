package com.cinemahub.cinemahub.lambda.cinema;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class CrearCineAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override
  public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (event != null && "PUT /cinemas/{id}".equals(String.valueOf(event.get("routeKey")))) {
      return new EditarCineAdminHandler().handleRequest(event, context);
    }
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");

    try {
      String body = requestBody(event);
      JsonNode request = JSON.readTree(body);
      String name = request.path("name").asText("").trim();
      if (name.isEmpty() || name.length() > 150) {
        return error(400, "Bad Request", "El nombre del cine es obligatorio y debe tener hasta 150 caracteres");
      }

      String sql = """
          INSERT INTO cinemas (name, department, province, district, address)
          VALUES (?, ?, ?, ?, ?)
          RETURNING id, name, department, province, district, address, phone, latitude, longitude
          """;
      try (Connection connection = DatabaseConnection.open();
           PreparedStatement statement = connection.prepareStatement(sql)) {
        statement.setString(1, name);
        statement.setString(2, optional(request, "department", 100));
        statement.setString(3, optional(request, "province", 100));
        statement.setString(4, optional(request, "district", 100));
        statement.setString(5, optional(request, "address", 255));
        statement.setQueryTimeout(15);

        try (ResultSet row = statement.executeQuery()) {
          if (!row.next()) return error(500, "Internal Server Error", "No se pudo crear el cine");
          Map<String, Object> cinema = new HashMap<>();
          cinema.put("id", row.getLong("id"));
          cinema.put("name", row.getString("name"));
          cinema.put("department", row.getString("department"));
          cinema.put("province", row.getString("province"));
          cinema.put("district", row.getString("district"));
          cinema.put("address", row.getString("address"));
          cinema.put("phone", row.getString("phone"));
          cinema.put("latitude", row.getBigDecimal("latitude"));
          cinema.put("longitude", row.getBigDecimal("longitude"));
          return response(201, JSON.writeValueAsString(cinema));
        }
      }
    } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException e) {
      return error(400, "Bad Request", "El contenido de la solicitud no es válido");
    } catch (Exception e) {
      context.getLogger().log("Error creando cine: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo crear el cine");
    }
  }

  private String requestBody(Map<String, Object> event) throws Exception {
    Object rawBody = event == null ? null : event.get("body");
    if (rawBody instanceof Map<?, ?> body) return JSON.writeValueAsString(body);
    if (!(rawBody instanceof String body) || body.isBlank()) return "{}";
    if (Boolean.TRUE.equals(event.get("isBase64Encoded"))) {
      return new String(Base64.getDecoder().decode(body), java.nio.charset.StandardCharsets.UTF_8);
    }
    return body;
  }

  private String optional(JsonNode request, String field, int maxLength) {
    String value = request.path(field).asText("").trim();
    if (value.isEmpty()) return null;
    if (value.length() > maxLength) throw new IllegalArgumentException("Campo demasiado largo");
    return value;
  }

  private static Map<String, Object> error(int status, String type, String message) {
    try {
      return response(status, JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(),
          "status", status, "error", type, "message", message)));
    } catch (Exception ignored) {
      return response(500, "{}");
    }
  }

  private static Map<String, Object> response(int status, String body) {
    return Map.of("statusCode", status,
        "headers", Map.of("content-type", "application/json; charset=utf-8"),
        "isBase64Encoded", false, "body", body);
  }
}

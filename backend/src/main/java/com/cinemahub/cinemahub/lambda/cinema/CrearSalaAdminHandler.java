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
import java.util.Map;

public class CrearSalaAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override
  public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");

    try {
      long cinemaId = pathId(event, "cinemaId");
      JsonNode request = JSON.readTree(requestBody(event));
      String name = request.path("name").asText("").trim();
      JsonNode capacityNode = request.path("capacity");
      if (name.isEmpty() || name.length() > 50 || !capacityNode.isIntegralNumber()) {
        return error(400, "Bad Request", "Indica un nombre de hasta 50 caracteres y una capacidad entera");
      }
      int capacity = capacityNode.asInt();
      if (capacity < 1 || capacity > 1000) {
        return error(400, "Bad Request", "La capacidad debe estar entre 1 y 1000 asientos");
      }

      String sql = """
          INSERT INTO rooms (cinema_id, name, capacity)
          SELECT ?, ?, ?
          WHERE EXISTS (SELECT 1 FROM cinemas WHERE id = ?)
          RETURNING id, cinema_id, name, type, capacity
          """;
      try (Connection connection = DatabaseConnection.open();
           PreparedStatement statement = connection.prepareStatement(sql)) {
        statement.setLong(1, cinemaId);
        statement.setString(2, name);
        statement.setInt(3, capacity);
        statement.setLong(4, cinemaId);
        statement.setQueryTimeout(15);
        try (ResultSet row = statement.executeQuery()) {
          if (!row.next()) return error(404, "Not Found", "No existe el cine indicado");
          return response(201, JSON.writeValueAsString(Map.of(
              "id", row.getLong("id"),
              "cinemaId", row.getLong("cinema_id"),
              "name", row.getString("name"),
              "type", row.getString("type"),
              "capacity", row.getInt("capacity"))));
        }
      }
    } catch (IllegalArgumentException | com.fasterxml.jackson.core.JsonProcessingException e) {
      return error(400, "Bad Request", "La solicitud no contiene datos válidos");
    } catch (Exception e) {
      context.getLogger().log("Error creando sala: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo crear la sala");
    }
  }

  private long pathId(Map<String, Object> event, String key) {
    Object parametersValue = event.get("pathParameters");
    if (!(parametersValue instanceof Map<?, ?> parameters)) throw new IllegalArgumentException();
    Object value = parameters.get(key);
    try {
      long id = Long.parseLong(String.valueOf(value));
      if (id <= 0) throw new IllegalArgumentException();
      return id;
    } catch (NumberFormatException e) {
      throw new IllegalArgumentException(e);
    }
  }

  private String requestBody(Map<String, Object> event) throws Exception {
    Object rawBody = event.get("body");
    if (rawBody instanceof Map<?, ?> body) return JSON.writeValueAsString(body);
    if (!(rawBody instanceof String body) || body.isBlank()) return "{}";
    if (Boolean.TRUE.equals(event.get("isBase64Encoded"))) {
      return new String(Base64.getDecoder().decode(body), java.nio.charset.StandardCharsets.UTF_8);
    }
    return body;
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

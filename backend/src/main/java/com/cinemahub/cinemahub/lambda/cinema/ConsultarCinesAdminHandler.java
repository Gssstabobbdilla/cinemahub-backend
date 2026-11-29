package com.cinemahub.cinemahub.lambda.cinema;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConsultarCinesAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    String sql = "SELECT id, name, department, province, district, address, phone, latitude, longitude "
        + "FROM cinemas ORDER BY name, id";
    try (Connection connection = DatabaseConnection.open();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setQueryTimeout(15);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> cinemas = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> cinema = new HashMap<>();
          cinema.put("id", rows.getLong("id"));
          cinema.put("name", rows.getString("name"));
          cinema.put("department", rows.getString("department"));
          cinema.put("province", rows.getString("province"));
          cinema.put("district", rows.getString("district"));
          cinema.put("address", rows.getString("address"));
          cinema.put("phone", rows.getString("phone"));
          cinema.put("latitude", rows.getBigDecimal("latitude"));
          cinema.put("longitude", rows.getBigDecimal("longitude"));
          cinemas.add(cinema);
        }
        return response(200, JSON.writeValueAsString(cinemas));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando cines para administración: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron consultar los cines");
    }
  }

  private static Map<String, Object> error(int status, String type, String message) {
    try {
      return response(status, JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(),
          "status", status, "error", type, "message", message)));
    } catch (Exception ignored) { return response(500, "{}"); }
  }

  private static Map<String, Object> response(int status, String body) {
    return Map.of("statusCode", status, "headers", Map.of("content-type", "application/json; charset=utf-8"),
        "isBase64Encoded", false, "body", body);
  }
}

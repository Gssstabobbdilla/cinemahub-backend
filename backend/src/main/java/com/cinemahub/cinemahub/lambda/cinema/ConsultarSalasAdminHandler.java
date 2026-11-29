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

public class ConsultarSalasAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    long cinemaId;
    try {
      Object path = event == null ? null : event.get("pathParameters");
      if (!(path instanceof Map<?, ?> values) || values.get("cinemaId") == null) throw new IllegalArgumentException();
      cinemaId = Long.parseLong(values.get("cinemaId").toString());
      if (cinemaId <= 0) throw new IllegalArgumentException();
    } catch (Exception e) { return error(400, "Bad Request", "El id del cine no es válido"); }

    String sql = "SELECT id, cinema_id, name, type, capacity FROM rooms WHERE cinema_id = ? ORDER BY name, id";
    try (Connection connection = DatabaseConnection.open();
         PreparedStatement statement = connection.prepareStatement(sql)) {
      statement.setLong(1, cinemaId);
      statement.setQueryTimeout(15);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> rooms = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> room = new HashMap<>();
          room.put("id", rows.getLong("id"));
          room.put("cinemaId", rows.getLong("cinema_id"));
          room.put("name", rows.getString("name"));
          room.put("type", rows.getString("type"));
          room.put("capacity", rows.getInt("capacity"));
          rooms.add(room);
        }
        return response(200, JSON.writeValueAsString(rooms));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando salas para administración: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron consultar las salas");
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

package com.cinemahub.cinemahub.lambda.movie;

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

public class ConsultarClasificacionesAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    if (event != null && "GET /genres".equals(String.valueOf(event.get("routeKey")))) {
      return new ConsultarGenerosAdminHandler().handleRequest(event, context);
    }
    try (Connection connection = DatabaseConnection.open();
         PreparedStatement statement = connection.prepareStatement(
             "SELECT id, code, description FROM classifications ORDER BY id")) {
      statement.setQueryTimeout(15);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> result = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> item = new HashMap<>();
          item.put("id", rows.getLong("id"));
          item.put("code", rows.getString("code"));
          item.put("description", rows.getString("description"));
          result.add(item);
        }
        return response(200, JSON.writeValueAsString(result));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando clasificaciones: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron cargar las clasificaciones");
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

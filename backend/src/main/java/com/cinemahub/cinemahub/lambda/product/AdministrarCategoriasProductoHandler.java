package com.cinemahub.cinemahub.lambda.product;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Map;
import java.util.List;

public class AdministrarCategoriasProductoHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    String method = httpMethod(event);
    try (Connection connection = DatabaseConnection.open()) {
      if ("GET".equals(method)) return list(connection);
      if ("POST".equals(method)) return create(connection, event);
      return error(405, "Method Not Allowed", "Método no permitido");
    } catch (SQLException e) {
      if ("23505".equals(e.getSQLState())) return error(409, "Conflict", "Ya existe una categoría con ese nombre");
      context.getLogger().log("Error administrando categorías de productos: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron administrar las categorías");
    } catch (Exception e) {
      context.getLogger().log("Error administrando categorías de productos: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron administrar las categorías");
    }
  }

  private Map<String, Object> list(Connection connection) throws Exception {
    try (PreparedStatement statement = connection.prepareStatement(
        "SELECT id, name FROM product_categories ORDER BY name, id")) {
      statement.setQueryTimeout(15);
      try (ResultSet rows = statement.executeQuery()) {
        List<Map<String, Object>> categories = new ArrayList<>();
        while (rows.next()) categories.add(Map.of("id", rows.getLong("id"), "name", rows.getString("name")));
        return response(200, JSON.writeValueAsString(categories));
      }
    }
  }

  private Map<String, Object> create(Connection connection, Map<String, Object> event) throws Exception {
    Object rawBody = event == null ? null : event.get("body");
    if (!(rawBody instanceof String body)) return error(400, "Bad Request", "Envía el nombre de la categoría");
    Map<String, Object> values = JSON.readValue(body, new TypeReference<>() {});
    Object rawName = values == null ? null : values.get("name");
    String name = rawName == null ? "" : rawName.toString().trim();
    if (name.isEmpty() || name.length() > 100) {
      return error(400, "Bad Request", "El nombre debe tener entre 1 y 100 caracteres");
    }
    try (PreparedStatement insert = connection.prepareStatement(
        "INSERT INTO product_categories (name) VALUES (?) RETURNING id, name")) {
      insert.setString(1, name);
      insert.setQueryTimeout(10);
      try (ResultSet row = insert.executeQuery()) {
        if (!row.next()) throw new SQLException("La categoría no devolvió un id");
        return response(201, JSON.writeValueAsString(Map.of("id", row.getLong("id"), "name", row.getString("name"))));
      }
    }
  }

  private String httpMethod(Map<String, Object> event) {
    Object context = event == null ? null : event.get("requestContext");
    if (context instanceof Map<?, ?> requestContext && requestContext.get("http") instanceof Map<?, ?> http
        && http.get("method") != null) return http.get("method").toString().toUpperCase();
    return "";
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

package com.cinemahub.cinemahub.lambda.product;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class EditarProductoAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try {
      long id = pathId(event);
      Map<String, Object> body = body(event);
      String name = text(body.get("name"));
      BigDecimal price = new BigDecimal(String.valueOf(body.get("price")));
      String imageUrl = optional(body.get("imageUrl"));
      String description = optional(body.get("description"));
      if (name.isBlank() || name.length() > 150 || price.signum() < 0 || price.scale() > 2
          || price.precision() - price.scale() > 8 || length(description) > 255 || length(imageUrl) > 500
          || !validHttps(imageUrl)) {
        return error(400, "Bad Request", "Revisa nombre, precio, descripción y URL HTTPS de imagen");
      }
      try (Connection connection = DatabaseConnection.open(); PreparedStatement statement = connection.prepareStatement("""
          UPDATE products p SET name = ?, price = ?, image_url = ?, description = ?
          FROM product_categories pc WHERE p.id = ? AND pc.id = p.category_id
          RETURNING p.id, p.category_id, pc.name AS category_name, p.name, p.description,
                    p.image_url, p.price, p.stock, p.status
          """)) {
        statement.setString(1, name);
        statement.setBigDecimal(2, price);
        statement.setString(3, imageUrl);
        statement.setString(4, description);
        statement.setLong(5, id);
        statement.setQueryTimeout(15);
        try (ResultSet row = statement.executeQuery()) {
          if (!row.next()) return error(404, "Not Found", "No existe el producto indicado");
          Map<String, Object> result = new HashMap<>();
          result.put("id", row.getLong("id"));
          result.put("categoryId", row.getLong("category_id"));
          result.put("categoryName", row.getString("category_name"));
          result.put("name", row.getString("name"));
          result.put("description", row.getString("description"));
          result.put("imageUrl", row.getString("image_url"));
          result.put("price", row.getBigDecimal("price"));
          result.put("stock", row.getInt("stock"));
          result.put("status", row.getString("status"));
          return response(200, JSON.writeValueAsString(result));
        }
      }
    } catch (Exception e) {
      if (e instanceof IllegalArgumentException || e instanceof com.fasterxml.jackson.core.JsonProcessingException)
        return error(400, "Bad Request", "La solicitud no contiene datos válidos");
      context.getLogger().log("Error editando producto: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo editar el producto");
    }
  }

  private static long pathId(Map<String, Object> event) {
    Object raw = event.get("pathParameters");
    if (!(raw instanceof Map<?, ?> params)) throw new IllegalArgumentException();
    long id = Long.parseLong(String.valueOf(params.get("id")));
    if (id < 1) throw new IllegalArgumentException();
    return id;
  }
  private static Map<String, Object> body(Map<String, Object> event) throws Exception {
    Object raw = event.get("body");
    if (raw instanceof Map<?, ?> map) return JSON.convertValue(map, new TypeReference<>() {});
    if (!(raw instanceof String value) || value.isBlank()) throw new IllegalArgumentException();
    if (Boolean.TRUE.equals(event.get("isBase64Encoded")))
      value = new String(java.util.Base64.getDecoder().decode(value), java.nio.charset.StandardCharsets.UTF_8);
    return JSON.readValue(value, new TypeReference<>() {});
  }
  private static String text(Object value) { return value == null ? "" : value.toString().trim(); }
  private static String optional(Object value) { String s = text(value); return s.isBlank() ? null : s; }
  private static int length(String value) { return value == null ? 0 : value.length(); }
  private static boolean validHttps(String value) {
    if (value == null) return true;
    try { URI uri = URI.create(value); return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null; }
    catch (Exception e) { return false; }
  }
  private static Map<String, Object> error(int status, String type, String message) {
    try { return response(status, JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(), "status", status, "error", type, "message", message))); }
    catch (Exception e) { return response(500, "{}"); }
  }
  private static Map<String, Object> response(int status, String body) {
    return Map.of("statusCode", status, "headers", Map.of("content-type", "application/json; charset=utf-8"), "isBase64Encoded", false, "body", body);
  }
}

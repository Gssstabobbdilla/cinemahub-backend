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
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class CrearProductoAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    String routeKey = event == null ? "" : String.valueOf(event.get("routeKey"));
    if ("POST /products/{id}/stock".equals(routeKey) || "GET /products/{id}/movements".equals(routeKey)) {
      return new AdministrarStockProductoHandler().handleRequest(event, context);
    }
    if ("PUT /products/{id}".equals(routeKey)) {
      return new EditarProductoAdminHandler().handleRequest(event, context);
    }
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    Request request;
    try { request = parse(event); }
    catch (Exception e) { return error(400, "Bad Request", "Completa nombre, precio y categoría con valores válidos"); }
    if (request.categoryId() <= 0 || request.name().isBlank() || request.name().length() > 150) {
      return error(400, "Bad Request", "El nombre y la categoría son obligatorios y deben ser válidos");
    }
    if (request.price().signum() < 0 || request.price().scale() > 2
        || request.price().precision() - request.price().scale() > 8) {
      return error(400, "Bad Request", "El precio no puede ser negativo y admite máximo dos decimales");
    }
    if (request.imageUrl() != null && request.imageUrl().length() > 500) {
      return error(400, "Bad Request", "La URL de imagen supera los 500 caracteres");
    }
    if (!validHttps(request.imageUrl())) return error(400, "Bad Request", "La imagen debe usar una URL HTTPS válida");

    try (Connection connection = DatabaseConnection.open()) {
      connection.setAutoCommit(false);
      try {
        long id;
        try (PreparedStatement insert = connection.prepareStatement("""
            INSERT INTO products (category_id, name, image_url, price, stock, status)
            VALUES (?, ?, ?, ?, 0, 'ACTIVE') RETURNING id
            """)) {
          insert.setLong(1, request.categoryId());
          insert.setString(2, request.name().trim());
          insert.setString(3, request.imageUrl());
          insert.setBigDecimal(4, request.price());
          insert.setQueryTimeout(10);
          try (ResultSet row = insert.executeQuery()) {
            if (!row.next()) throw new SQLException("El producto no devolvió un id");
            id = row.getLong(1);
          }
        }
        Map<String, Object> product = readProduct(connection, id);
        connection.commit();
        return response(201, JSON.writeValueAsString(product));
      } catch (SQLException e) {
        connection.rollback();
        if ("23503".equals(e.getSQLState())) return error(404, "Not Found", "La categoría seleccionada no existe");
        throw e;
      } catch (Exception e) {
        connection.rollback();
        throw e;
      }
    } catch (Exception e) {
      context.getLogger().log("Error creando producto: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo crear el producto");
    }
  }

  private Map<String, Object> readProduct(Connection connection, long id) throws Exception {
    String sql = """
        SELECT p.id, p.category_id, pc.name AS category_name, p.name, p.description,
               p.image_url, p.price, p.stock, p.status
        FROM products p JOIN product_categories pc ON pc.id = p.category_id WHERE p.id = ?
        """;
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setLong(1, id);
      query.setQueryTimeout(10);
      try (ResultSet row = query.executeQuery()) {
        if (!row.next()) throw new SQLException("No se pudo leer el producto creado");
        Map<String, Object> product = new HashMap<>();
        product.put("id", row.getLong("id"));
        product.put("categoryId", row.getLong("category_id"));
        product.put("categoryName", row.getString("category_name"));
        product.put("name", row.getString("name"));
        product.put("description", row.getString("description"));
        product.put("imageUrl", row.getString("image_url"));
        product.put("price", row.getBigDecimal("price"));
        product.put("stock", row.getInt("stock"));
        product.put("status", row.getString("status"));
        return product;
      }
    }
  }

  private Request parse(Map<String, Object> event) throws Exception {
    Object rawBody = event == null ? null : event.get("body");
    if (!(rawBody instanceof String body)) throw new IllegalArgumentException();
    Map<String, Object> values = JSON.readValue(body, new TypeReference<>() {});
    if (values == null) throw new IllegalArgumentException();
    Object rawPrice = values.get("price");
    if (rawPrice == null) throw new IllegalArgumentException();
    return new Request(longValue(values.get("categoryId")), string(values.get("name")),
        new BigDecimal(rawPrice.toString()), optionalString(values.get("imageUrl")));
  }

  private static String string(Object value) { return value == null ? "" : value.toString().trim(); }
  private static String optionalString(Object value) { String result = string(value); return result.isBlank() ? null : result; }
  private static long longValue(Object value) { return value == null ? 0 : new BigDecimal(value.toString()).longValueExact(); }
  private static boolean validHttps(String value) {
    if (value == null) return true;
    try { URI uri = URI.create(value.trim()); return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null; }
    catch (Exception e) { return false; }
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

  private record Request(long categoryId, String name, BigDecimal price, String imageUrl) {}
}

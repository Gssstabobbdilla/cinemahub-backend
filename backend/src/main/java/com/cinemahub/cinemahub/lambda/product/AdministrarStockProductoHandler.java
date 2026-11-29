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
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin stock adjustment and movement history for the existing inventory tables. */
public class AdministrarStockProductoHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    String route = String.valueOf(event == null ? "" : event.get("routeKey"));
    try {
      long productId = pathId(event);
      if ("GET /products/{id}/movements".equals(route)) return listMovements(productId);
      if (!"POST /products/{id}/stock".equals(route)) return error(404, "Not Found", "Ruta no encontrada");
      Map<String, Object> body = body(event);
      String type = String.valueOf(body.getOrDefault("movementType", ""));
      int quantity = Integer.parseInt(String.valueOf(body.get("quantity")));
      if (!(type.equals("IN") || type.equals("OUT") || type.equals("ADJUSTMENT")) || quantity <= 0) {
        return error(400, "Bad Request", "Tipo de movimiento o cantidad no válidos");
      }
      try (Connection c = DatabaseConnection.open()) {
        c.setAutoCommit(false);
        try {
          int stock;
          String name;
          try (PreparedStatement q = c.prepareStatement("SELECT name, stock FROM products WHERE id = ? FOR UPDATE")) {
            q.setLong(1, productId); q.setQueryTimeout(15);
            try (ResultSet r = q.executeQuery()) {
              if (!r.next()) { c.rollback(); return error(404, "Not Found", "No se encontró el producto"); }
              name = r.getString("name"); stock = r.getInt("stock");
            }
          }
          int delta = type.equals("OUT") ? -quantity : quantity;
          int newStock = Math.addExact(stock, delta);
          if (newStock < 0) { c.rollback(); return error(409, "Conflict", "Stock insuficiente para " + name); }
          try (PreparedStatement u = c.prepareStatement("UPDATE products SET stock = ? WHERE id = ?")) {
            u.setInt(1, newStock); u.setLong(2, productId); u.setQueryTimeout(15); u.executeUpdate();
          }
          Map<String, Object> movement;
          try (PreparedStatement i = c.prepareStatement("""
              INSERT INTO inventory_movements (product_id, movement_type, quantity)
              VALUES (?, ?, ?) RETURNING id, created_at
              """)) {
            i.setLong(1, productId); i.setString(2, type); i.setInt(3, quantity); i.setQueryTimeout(15);
            try (ResultSet r = i.executeQuery()) {
              if (!r.next()) throw new IllegalStateException("No se registró el movimiento");
              movement = new HashMap<>(); movement.put("id", r.getLong("id"));
              movement.put("productId", productId); movement.put("movementType", type);
              movement.put("quantity", quantity);
              movement.put("createdAt", r.getTimestamp("created_at").toInstant().toString());
            }
          }
          c.commit();
          return response(201, JSON.writeValueAsString(movement));
        } catch (Exception e) { c.rollback(); throw e; }
      }
    } catch (NumberFormatException | ArithmeticException e) {
      return error(400, "Bad Request", "La cantidad debe ser un entero válido");
    } catch (IllegalArgumentException e) { return error(400, "Bad Request", "El producto indicado no es válido"); }
    catch (Exception e) {
      context.getLogger().log("Error ajustando stock: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo actualizar el stock");
    }
  }

  private Map<String, Object> listMovements(long id) throws Exception {
    List<Map<String, Object>> result = new ArrayList<>();
    try (Connection c = DatabaseConnection.open(); PreparedStatement q = c.prepareStatement("""
        SELECT id, product_id, movement_type, quantity, created_at
        FROM inventory_movements WHERE product_id = ? ORDER BY created_at DESC, id DESC
        """)) {
      q.setLong(1, id); q.setQueryTimeout(15);
      try (ResultSet rows = q.executeQuery()) {
        while (rows.next()) {
          Map<String, Object> item = new HashMap<>(); item.put("id", rows.getLong("id"));
          item.put("productId", rows.getLong("product_id")); item.put("movementType", rows.getString("movement_type"));
          item.put("quantity", rows.getInt("quantity")); item.put("createdAt", rows.getTimestamp("created_at").toInstant().toString());
          result.add(item);
        }
      }
    }
    return response(200, JSON.writeValueAsString(result));
  }

  private long pathId(Map<String, Object> event) {
    Object raw = event == null ? null : event.get("pathParameters");
    if (!(raw instanceof Map<?, ?> p)) throw new IllegalArgumentException();
    long id = Long.parseLong(String.valueOf(p.get("id")));
    if (id < 1) throw new IllegalArgumentException();
    return id;
  }
  private Map<String, Object> body(Map<String, Object> event) throws Exception {
    Object raw = event == null ? null : event.get("body");
    if (!(raw instanceof String s)) throw new IllegalArgumentException();
    Map<String, Object> map = JSON.readValue(s, new TypeReference<>() {});
    if (map == null) throw new IllegalArgumentException();
    return map;
  }
  private static Map<String, Object> error(int s, String type, String message) {
    try { return response(s, JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(), "status", s, "error", type, "message", message))); }
    catch (Exception e) { return response(500, "{}"); }
  }
  private static Map<String, Object> response(int status, String body) {
    return Map.of("statusCode", status, "headers", Map.of("content-type", "application/json; charset=utf-8"), "isBase64Encoded", false, "body", body);
  }
}

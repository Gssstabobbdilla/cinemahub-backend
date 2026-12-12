package com.cinemahub.cinemahub.lambda.showtime;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.Map;

public class CancelarFuncionAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    long id;
    try {
      Object path = event == null ? null : event.get("pathParameters");
      if (!(path instanceof Map<?, ?> values) || values.get("id") == null) throw new IllegalArgumentException();
      id = Long.parseLong(values.get("id").toString());
      if (id <= 0) throw new IllegalArgumentException();
    } catch (Exception e) { return error(400, "Bad Request", "El id de la función no es válido"); }

    try (Connection connection = DatabaseConnection.open()) {
      connection.setAutoCommit(false);
      try {
        String status;
        try (PreparedStatement query = connection.prepareStatement(
            "SELECT status FROM showtimes WHERE id = ? FOR UPDATE")) {
          query.setLong(1, id);
          query.setQueryTimeout(10);
          try (ResultSet row = query.executeQuery()) {
            if (!row.next()) {
              connection.rollback();
              return error(404, "Not Found", "La función no existe");
            }
            status = row.getString("status");
          }
        }
        if ("CANCELLED".equals(status)) {
          connection.commit();
          return noContent();
        }
        if (!"SCHEDULED".equals(status)) {
          connection.rollback();
          return error(409, "Conflict", "Solo se pueden cancelar funciones programadas");
        }
        try (PreparedStatement reservations = connection.prepareStatement("""
            SELECT EXISTS (
              SELECT 1 FROM reservation_seats rs
              JOIN reservations r ON r.id = rs.reservation_id
              WHERE rs.showtime_id = ? AND r.status IN ('PENDING', 'CONFIRMED')
            )
            """)) {
          reservations.setLong(1, id);
          reservations.setQueryTimeout(10);
          try (ResultSet row = reservations.executeQuery()) {
            if (row.next() && row.getBoolean(1)) {
              connection.rollback();
              return error(409, "Conflict", "No se puede cancelar: hay reservas pendientes o confirmadas");
            }
          }
        }
        try (PreparedStatement update = connection.prepareStatement(
            "UPDATE showtimes SET status = 'CANCELLED' WHERE id = ?")) {
          update.setLong(1, id);
          update.setQueryTimeout(10);
          update.executeUpdate();
        }
        connection.commit();
        return noContent();
      } catch (Exception e) {
        connection.rollback();
        throw e;
      }
    } catch (Exception e) {
      context.getLogger().log("Error cancelando función: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo cancelar la función");
    }
  }

  private static Map<String, Object> error(int status, String type, String message) {
    String body = "{\"timestamp\":\"" + Instant.now() + "\",\"status\":" + status
        + ",\"error\":\"" + type + "\",\"message\":\"" + message + "\"}";
    return Map.of("statusCode", status, "headers", Map.of("content-type", "application/json; charset=utf-8"),
        "isBase64Encoded", false, "body", body);
  }

  private static Map<String, Object> noContent() {
    return Map.of("statusCode", 204, "headers", Map.of("content-type", "application/json; charset=utf-8"),
        "isBase64Encoded", false, "body", "");
  }
}

package com.cinemahub.cinemahub.lambda.showtime;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class CrearFuncionAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String RESPONSE_SQL = """
      SELECT s.id, s.movie_id, m.title AS movie_title, s.room_id, r.name AS room_name,
             c.name AS cinema_name, s.show_date, s.start_time, s.end_time, s.language,
             s.format, s.base_price, s.status
      FROM showtimes s
      JOIN movies m ON m.id = s.movie_id
      JOIN rooms r ON r.id = s.room_id
      JOIN cinemas c ON c.id = r.cinema_id
      WHERE s.id = ?
      """;

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    Request request;
    try { request = parse(event); }
    catch (Exception e) { return error(400, "Bad Request", "Completa los datos de la función con valores válidos"); }

    if (request.movieId() <= 0 || request.roomId() <= 0) {
      return error(400, "Bad Request", "Selecciona una película y una sala válidas");
    }
    if (request.showDate().isBefore(LocalDate.now())) {
      return error(400, "Bad Request", "La fecha de la función no puede estar en el pasado");
    }
    if (!request.endTime().isAfter(request.startTime())) {
      return error(400, "Bad Request", "La hora de fin debe ser posterior a la hora de inicio");
    }
    if (request.basePrice().signum() < 0 || request.basePrice().scale() > 2
        || request.basePrice().precision() - request.basePrice().scale() > 8) {
      return error(400, "Bad Request", "El precio debe ser positivo y tener máximo dos decimales");
    }

    try (Connection connection = DatabaseConnection.open()) {
      connection.setAutoCommit(false);
      try {
        // Serialize schedule writes for a room so overlapping submissions cannot race.
        try (PreparedStatement lock = connection.prepareStatement("SELECT id FROM rooms WHERE id = ? FOR UPDATE")) {
          lock.setLong(1, request.roomId());
          lock.setQueryTimeout(10);
          try (ResultSet room = lock.executeQuery()) {
            if (!room.next()) {
              connection.rollback();
              return error(404, "Not Found", "La sala seleccionada no existe");
            }
          }
        }
        try (PreparedStatement movie = connection.prepareStatement("SELECT id FROM movies WHERE id = ?")) {
          movie.setLong(1, request.movieId());
          movie.setQueryTimeout(10);
          try (ResultSet result = movie.executeQuery()) {
            if (!result.next()) {
              connection.rollback();
              return error(404, "Not Found", "La película seleccionada no existe");
            }
          }
        }
        if (overlaps(connection, request)) {
          connection.rollback();
          return error(409, "Conflict", "Ese horario se cruza con otra función de la sala");
        }

        long id;
        String insertSql = """
            INSERT INTO showtimes (movie_id, room_id, show_date, start_time, end_time,
                                   language, format, base_price, status)
            VALUES (?, ?, ?, ?, ?, 'ES', '2D', ?, 'SCHEDULED')
            RETURNING id
            """;
        try (PreparedStatement insert = connection.prepareStatement(insertSql)) {
          insert.setLong(1, request.movieId());
          insert.setLong(2, request.roomId());
          insert.setObject(3, request.showDate());
          insert.setObject(4, request.startTime());
          insert.setObject(5, request.endTime());
          insert.setBigDecimal(6, request.basePrice());
          insert.setQueryTimeout(10);
          try (ResultSet result = insert.executeQuery()) {
            if (!result.next()) throw new SQLException("La función no devolvió un id");
            id = result.getLong(1);
          }
        }
        Map<String, Object> created = readShowtime(connection, id);
        connection.commit();
        return response(201, JSON.writeValueAsString(created));
      } catch (SQLException e) {
        connection.rollback();
        if ("23505".equals(e.getSQLState())) {
          return error(409, "Conflict", "Ya existe una función en esa sala, fecha y hora");
        }
        throw e;
      } catch (Exception e) {
        connection.rollback();
        throw e;
      }
    } catch (Exception e) {
      context.getLogger().log("Error creando función: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo crear la función");
    }
  }

  private boolean overlaps(Connection connection, Request request) throws SQLException {
    String sql = """
        SELECT EXISTS (
          SELECT 1 FROM showtimes
          WHERE room_id = ? AND show_date = ? AND status <> 'CANCELLED'
            AND start_time < ? AND end_time > ?
        )
        """;
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setLong(1, request.roomId());
      query.setObject(2, request.showDate());
      query.setObject(3, request.endTime());
      query.setObject(4, request.startTime());
      query.setQueryTimeout(10);
      try (ResultSet row = query.executeQuery()) { return row.next() && row.getBoolean(1); }
    }
  }

  private Map<String, Object> readShowtime(Connection connection, long id) throws Exception {
    try (PreparedStatement query = connection.prepareStatement(RESPONSE_SQL)) {
      query.setLong(1, id);
      query.setQueryTimeout(10);
      try (ResultSet row = query.executeQuery()) {
        if (!row.next()) throw new SQLException("No se pudo leer la función creada");
        Map<String, Object> value = new HashMap<>();
        value.put("id", row.getLong("id"));
        value.put("movieId", row.getLong("movie_id"));
        value.put("movieTitle", row.getString("movie_title"));
        value.put("roomId", row.getLong("room_id"));
        value.put("roomName", row.getString("room_name"));
        value.put("cinemaName", row.getString("cinema_name"));
        value.put("showDate", row.getDate("show_date").toLocalDate().toString());
        value.put("startTime", row.getTime("start_time").toLocalTime().toString());
        value.put("endTime", row.getTime("end_time").toLocalTime().toString());
        value.put("language", row.getString("language"));
        value.put("format", row.getString("format"));
        value.put("basePrice", row.getBigDecimal("base_price"));
        value.put("status", row.getString("status"));
        return value;
      }
    }
  }

  private Request parse(Map<String, Object> event) throws Exception {
    Object bodyValue = event == null ? null : event.get("body");
    String body = bodyValue instanceof String text ? text : JSON.writeValueAsString(bodyValue);
    if (Boolean.TRUE.equals(event.get("isBase64Encoded"))) {
      body = new String(Base64.getDecoder().decode(body), StandardCharsets.UTF_8);
    }
    Map<String, Object> values = JSON.readValue(body, new TypeReference<>() {});
    long movieId = longValue(values.get("movieId"));
    long roomId = longValue(values.get("roomId"));
    LocalDate showDate = LocalDate.parse(String.valueOf(values.get("showDate")));
    LocalTime startTime = LocalTime.parse(String.valueOf(values.get("startTime")));
    LocalTime endTime = LocalTime.parse(String.valueOf(values.get("endTime")));
    BigDecimal basePrice = new BigDecimal(String.valueOf(values.get("basePrice")));
    return new Request(movieId, roomId, showDate, startTime, endTime, basePrice);
  }

  private long longValue(Object value) {
    if (value == null) throw new IllegalArgumentException();
    return value instanceof Number number ? number.longValue() : Long.parseLong(value.toString());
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

  private record Request(long movieId, long roomId, LocalDate showDate, LocalTime startTime,
                         LocalTime endTime, BigDecimal basePrice) {}
}

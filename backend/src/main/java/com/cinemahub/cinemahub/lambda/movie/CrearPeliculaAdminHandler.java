package com.cinemahub.cinemahub.lambda.movie;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.cinemahub.cinemahub.lambda.shared.MovieCatalogCache;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

public class CrearPeliculaAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    String routeKey = event == null ? "" : String.valueOf(event.get("routeKey"));
    if (routeKey.startsWith("PATCH /movies/") || routeKey.endsWith("/genres") || routeKey.contains("/genres/")) {
      Map<String, Object> response = new AdministrarGenerosEstadoPeliculaHandler().handleRequest(event, context);
      invalidateAfterSuccessfulWrite(routeKey, response);
      return response;
    }
    if ("PUT /movies/{id}".equals(routeKey)) {
      Map<String, Object> response = new EditarPeliculaAdminHandler().handleRequest(event, context);
      invalidateAfterSuccessfulWrite(routeKey, response);
      return response;
    }
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    MovieRequest request;
    try { request = parse(event); }
    catch (Exception e) { return error(400, "Bad Request", "Completa los datos de la película con valores válidos"); }
    if (request.title().isBlank() || request.title().length() > 200 || request.duration() <= 0
        || request.classificationId() <= 0) {
      return error(400, "Bad Request", "Título, duración y clasificación son obligatorios y deben ser válidos");
    }
    if (length(request.synopsis()) > 2000 || length(request.posterUrl()) > 500 || length(request.trailerUrl()) > 500) {
      return error(400, "Bad Request", "La sinopsis o las URL superan la longitud permitida");
    }
    if (!validHttps(request.posterUrl()) || !validHttps(request.trailerUrl())) {
      return error(400, "Bad Request", "El póster y el tráiler deben ser URL HTTPS válidas");
    }

    try (Connection connection = DatabaseConnection.open()) {
      connection.setAutoCommit(false);
      try {
        long id;
        String sql = """
            INSERT INTO movies (title, synopsis, duration, release_date, poster_url, trailer_url, classification_id, status)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE')
            RETURNING id
            """;
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
          insert.setString(1, request.title().trim());
          insert.setString(2, emptyToNull(request.synopsis()));
          insert.setInt(3, request.duration());
          insert.setObject(4, request.releaseDate());
          insert.setString(5, emptyToNull(request.posterUrl()));
          insert.setString(6, emptyToNull(request.trailerUrl()));
          insert.setLong(7, request.classificationId());
          insert.setQueryTimeout(10);
          try (ResultSet row = insert.executeQuery()) {
            if (!row.next()) throw new SQLException("La película no devolvió un id");
            id = row.getLong(1);
          }
        }
        Map<String, Object> movie = readMovie(connection, id);
        connection.commit();
        MovieCatalogCache.invalidate();
        return response(201, JSON.writeValueAsString(movie));
      } catch (SQLException e) {
        connection.rollback();
        if ("23503".equals(e.getSQLState())) return error(404, "Not Found", "La clasificación seleccionada no existe");
        throw e;
      } catch (Exception e) {
        connection.rollback();
        throw e;
      }
    } catch (Exception e) {
      context.getLogger().log("Error creando película: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo crear la película");
    }
  }

  private Map<String, Object> readMovie(Connection connection, long id) throws Exception {
    String sql = """
        SELECT m.id, m.title, m.synopsis, m.duration, m.release_date, m.poster_url, m.trailer_url,
               m.status, c.id AS classification_id, c.code AS classification_code,
               c.description AS classification_description
        FROM movies m JOIN classifications c ON c.id = m.classification_id WHERE m.id = ?
        """;
    try (PreparedStatement query = connection.prepareStatement(sql)) {
      query.setLong(1, id);
      query.setQueryTimeout(10);
      try (ResultSet row = query.executeQuery()) {
        if (!row.next()) throw new SQLException("No se pudo leer la película creada");
        Map<String, Object> classification = new HashMap<>();
        classification.put("id", row.getLong("classification_id"));
        classification.put("code", row.getString("classification_code"));
        classification.put("description", row.getString("classification_description"));
        Map<String, Object> movie = new HashMap<>();
        movie.put("id", row.getLong("id"));
        movie.put("title", row.getString("title"));
        movie.put("synopsis", row.getString("synopsis"));
        movie.put("duration", row.getInt("duration"));
        movie.put("releaseDate", row.getDate("release_date") == null ? null : row.getDate("release_date").toLocalDate().toString());
        movie.put("posterUrl", row.getString("poster_url"));
        movie.put("trailerUrl", row.getString("trailer_url"));
        movie.put("classification", classification);
        movie.put("status", row.getString("status"));
        return movie;
      }
    }
  }

  private MovieRequest parse(Map<String, Object> event) throws Exception {
    Object rawBody = event == null ? null : event.get("body");
    if (!(rawBody instanceof String body)) throw new IllegalArgumentException();
    Map<String, Object> values = JSON.readValue(body, new TypeReference<>() {});
    if (values == null) throw new IllegalArgumentException();
    String title = string(values.get("title"));
    int duration = integer(values.get("duration"));
    long classificationId = longValue(values.get("classificationId"));
    String synopsis = optionalString(values.get("synopsis"));
    String release = optionalString(values.get("releaseDate"));
    LocalDate releaseDate = release == null ? null : LocalDate.parse(release);
    return new MovieRequest(title, duration, classificationId, synopsis, releaseDate,
        optionalString(values.get("posterUrl")), optionalString(values.get("trailerUrl")));
  }

  private static String string(Object value) { return value == null ? "" : value.toString().trim(); }
  private static String optionalString(Object value) { String result = string(value); return result.isBlank() ? null : result; }
  private static int integer(Object value) { return value == null ? 0 : new java.math.BigDecimal(value.toString()).intValueExact(); }
  private static long longValue(Object value) { return value == null ? 0 : new java.math.BigDecimal(value.toString()).longValueExact(); }
  private static int length(String value) { return value == null ? 0 : value.length(); }
  private static String emptyToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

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

  private static void invalidateAfterSuccessfulWrite(String routeKey, Map<String, Object> response) {
    if (("PUT /movies/{id}".equals(routeKey) || "PATCH /movies/{id}/status".equals(routeKey))
        && response.get("statusCode") instanceof Number status && status.intValue() >= 200 && status.intValue() < 300) {
      MovieCatalogCache.invalidate();
    }
  }

  private record MovieRequest(String title, int duration, long classificationId, String synopsis,
                              LocalDate releaseDate, String posterUrl, String trailerUrl) {}
}

package com.cinemahub.cinemahub.lambda.movie;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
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

public class EditarPeliculaAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try {
      long id = pathId(event);
      Map<String, Object> body = body(event);
      String title = text(body.get("title"));
      int duration = Integer.parseInt(String.valueOf(body.get("duration")));
      long classificationId = Long.parseLong(String.valueOf(body.get("classificationId")));
      String synopsis = optional(body.get("synopsis"));
      String releaseText = optional(body.get("releaseDate"));
      LocalDate releaseDate = releaseText == null ? null : LocalDate.parse(releaseText);
      String posterUrl = optional(body.get("posterUrl"));
      String trailerUrl = optional(body.get("trailerUrl"));
      if (title.isBlank() || title.length() > 200 || duration <= 0 || classificationId <= 0
          || length(synopsis) > 2000 || length(posterUrl) > 500 || length(trailerUrl) > 500
          || !validHttps(posterUrl) || !validHttps(trailerUrl)) {
        return error(400, "Bad Request", "Revisa título, duración, clasificación y URL HTTPS del póster/tráiler");
      }
      try (Connection connection = DatabaseConnection.open()) {
        connection.setAutoCommit(false);
        try {
          try (PreparedStatement update = connection.prepareStatement("""
              UPDATE movies SET title = ?, synopsis = ?, duration = ?, release_date = ?, poster_url = ?,
                trailer_url = ?, classification_id = ? WHERE id = ?
              """)) {
            update.setString(1, title);
            update.setString(2, synopsis);
            update.setInt(3, duration);
            update.setObject(4, releaseDate);
            update.setString(5, posterUrl);
            update.setString(6, trailerUrl);
            update.setLong(7, classificationId);
            update.setLong(8, id);
            update.setQueryTimeout(15);
            if (update.executeUpdate() == 0) return error(404, "Not Found", "No existe la película indicada");
          }
          Map<String, Object> result = readMovie(connection, id);
          connection.commit();
          return response(200, JSON.writeValueAsString(result));
        } catch (SQLException e) {
          connection.rollback();
          if ("23503".equals(e.getSQLState())) return error(404, "Not Found", "La clasificación seleccionada no existe");
          throw e;
        } catch (Exception e) {
          connection.rollback();
          throw e;
        }
      }
    } catch (Exception e) {
      if (e instanceof IllegalArgumentException || e instanceof com.fasterxml.jackson.core.JsonProcessingException || e instanceof java.time.DateTimeException)
        return error(400, "Bad Request", "La solicitud no contiene datos válidos");
      context.getLogger().log("Error editando película: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo editar la película");
    }
  }

  private Map<String, Object> readMovie(Connection c, long id) throws Exception {
    try (PreparedStatement q = c.prepareStatement("""
        SELECT m.id, m.title, m.synopsis, m.duration, m.release_date, m.poster_url, m.trailer_url,
               m.status, c.id AS classification_id, c.code AS classification_code,
               c.description AS classification_description
        FROM movies m JOIN classifications c ON c.id = m.classification_id WHERE m.id = ?
        """)) {
      q.setLong(1, id); q.setQueryTimeout(10);
      try (ResultSet row = q.executeQuery()) {
        if (!row.next()) throw new SQLException("No se pudo recuperar película actualizada");
        Map<String, Object> classification = new HashMap<>();
        classification.put("id", row.getLong("classification_id"));
        classification.put("code", row.getString("classification_code"));
        classification.put("description", row.getString("classification_description"));
        Map<String, Object> movie = new HashMap<>();
        movie.put("id", row.getLong("id")); movie.put("title", row.getString("title"));
        movie.put("synopsis", row.getString("synopsis")); movie.put("duration", row.getInt("duration"));
        movie.put("releaseDate", row.getDate("release_date") == null ? null : row.getDate("release_date").toLocalDate().toString());
        movie.put("posterUrl", row.getString("poster_url")); movie.put("trailerUrl", row.getString("trailer_url"));
        movie.put("classification", classification); movie.put("status", row.getString("status"));
        return movie;
      }
    }
  }
  private static long pathId(Map<String, Object> e) { Object p=e.get("pathParameters"); if (!(p instanceof Map<?,?> m)) throw new IllegalArgumentException(); long id=Long.parseLong(String.valueOf(m.get("id"))); if(id<1) throw new IllegalArgumentException(); return id; }
  private static Map<String,Object> body(Map<String,Object> e) throws Exception { Object b=e.get("body"); if(b instanceof Map<?,?> m)return JSON.convertValue(m,new TypeReference<>(){}); if(!(b instanceof String s)||s.isBlank())throw new IllegalArgumentException(); if(Boolean.TRUE.equals(e.get("isBase64Encoded")))s=new String(java.util.Base64.getDecoder().decode(s),java.nio.charset.StandardCharsets.UTF_8); return JSON.readValue(s,new TypeReference<>(){}); }
  private static String text(Object x){return x==null?"":x.toString().trim();} private static String optional(Object x){String s=text(x);return s.isBlank()?null:s;} private static int length(String s){return s==null?0:s.length();}
  private static boolean validHttps(String s){if(s==null)return true;try{URI u=URI.create(s);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null;}catch(Exception e){return false;}}
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

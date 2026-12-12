package com.cinemahub.cinemahub.lambda.movie;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Routes movie genre management and status updates through the existing movie Lambda. */
public class AdministrarGenerosEstadoPeliculaHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    String route = String.valueOf(event == null ? "" : event.get("routeKey"));
    try (Connection c = DatabaseConnection.open()) {
      if ("GET /movies/{id}/genres".equals(route)) return genres(c, id(event, "id"));
      if ("POST /movies/{id}/genres".equals(route)) return addGenre(c, event);
      if ("DELETE /movies/{id}/genres/{genreId}".equals(route)) return removeGenre(c, event);
      if ("PATCH /movies/{id}/status".equals(route)) return changeStatus(c, event);
      return error(404, "Not Found", "Ruta no encontrada");
    } catch (IllegalArgumentException e) { return error(400, "Bad Request", "Los datos enviados no son válidos"); }
    catch (SQLException e) {
      if ("23503".equals(e.getSQLState())) return error(404, "Not Found", "No se encontró la película o el género");
      if ("23505".equals(e.getSQLState())) return error(409, "Conflict", "El género ya está asignado a esta película");
      context.getLogger().log("Error administrando película: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo actualizar la película");
    } catch (Exception e) {
      context.getLogger().log("Error administrando película: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo consultar la película");
    }
  }
  private Map<String,Object> genres(Connection c, long movieId) throws Exception {
    List<Map<String,Object>> result = new ArrayList<>();
    try (PreparedStatement q = c.prepareStatement("SELECT g.id,g.name FROM movie_genres mg JOIN genres g ON g.id=mg.genre_id WHERE mg.movie_id=? ORDER BY g.name")) {
      q.setLong(1,movieId); q.setQueryTimeout(15);
      try(ResultSet rows=q.executeQuery()){while(rows.next()){Map<String,Object> x=new HashMap<>();x.put("id",rows.getLong("id"));x.put("name",rows.getString("name"));result.add(x);}}
    }
    return response(200,JSON.writeValueAsString(result));
  }
  private Map<String,Object> addGenre(Connection c, Map<String,Object> event) throws Exception {
    long movieId=id(event,"id");
    Object raw=event.get("body"); if(!(raw instanceof String body)) throw new IllegalArgumentException();
    Map<String,Object> values=JSON.readValue(body,new TypeReference<>(){});
    if (values == null) throw new IllegalArgumentException();
    long genreId=Long.parseLong(String.valueOf(values.get("genreId")));
    try(PreparedStatement q=c.prepareStatement("INSERT INTO movie_genres(movie_id,genre_id) VALUES (?,?)")){q.setLong(1,movieId);q.setLong(2,genreId);q.setQueryTimeout(15);q.executeUpdate();}
    return response(201,"");
  }
  private Map<String,Object> removeGenre(Connection c, Map<String,Object> event) throws Exception {
    long movieId=id(event,"id"), genreId=id(event,"genreId");
    try(PreparedStatement q=c.prepareStatement("DELETE FROM movie_genres WHERE movie_id=? AND genre_id=?")){q.setLong(1,movieId);q.setLong(2,genreId);q.setQueryTimeout(15);if(q.executeUpdate()==0)return error(404,"Not Found","La relación película-género no existe");}
    return response(204,"");
  }
  private Map<String,Object> changeStatus(Connection c, Map<String,Object> event) throws Exception {
    long movieId=id(event,"id"); Object raw=event.get("body"); if(!(raw instanceof String body)) throw new IllegalArgumentException();
    Map<String,Object> values=JSON.readValue(body,new TypeReference<>(){}); String status=String.valueOf(values.get("status"));
    if(!List.of("ACTIVE","INACTIVE","COMING_SOON","ARCHIVED").contains(status)) throw new IllegalArgumentException();
    try(PreparedStatement q=c.prepareStatement("UPDATE movies SET status=? WHERE id=? RETURNING id,title,synopsis,duration,release_date,poster_url,trailer_url,status,classification_id")){
      q.setString(1,status);q.setLong(2,movieId);q.setQueryTimeout(15);
      try(ResultSet r=q.executeQuery()){if(!r.next())return error(404,"Not Found","No se encontró la película");
        Map<String,Object> m=new HashMap<>();m.put("id",r.getLong("id"));m.put("title",r.getString("title"));m.put("synopsis",r.getString("synopsis"));m.put("duration",r.getInt("duration"));m.put("releaseDate",r.getDate("release_date")==null?null:r.getDate("release_date").toLocalDate().toString());m.put("posterUrl",r.getString("poster_url"));m.put("trailerUrl",r.getString("trailer_url"));m.put("status",r.getString("status"));
        try(PreparedStatement cl=c.prepareStatement("SELECT id,code,description FROM classifications WHERE id=?")){cl.setLong(1,r.getLong("classification_id"));try(ResultSet cr=cl.executeQuery()){if(cr.next()){Map<String,Object> classification=new HashMap<>();classification.put("id",cr.getLong("id"));classification.put("code",cr.getString("code"));classification.put("description",cr.getString("description"));m.put("classification",classification);}}}
        return response(200,JSON.writeValueAsString(m));}
    }
  }
  private long id(Map<String,Object> event,String key){Object raw=event.get("pathParameters");if(!(raw instanceof Map<?,?> p))throw new IllegalArgumentException();long id=Long.parseLong(String.valueOf(p.get(key)));if(id<1)throw new IllegalArgumentException();return id;}
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

package com.cinemahub.cinemahub.lambda.cinema;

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
import java.util.HashMap;
import java.util.Map;

public class EditarCineAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try {
      Object p = event.get("pathParameters");
      if (!(p instanceof Map<?, ?> params)) throw new IllegalArgumentException();
      long id = Long.parseLong(String.valueOf(params.get("id")));
      if (id < 1) throw new IllegalArgumentException();
      Map<String, Object> body = parseBody(event);
      String name = text(body.get("name"));
      if (name.isBlank() || name.length() > 150 || length(body, "department") > 100
          || length(body, "province") > 100 || length(body, "district") > 100 || length(body, "address") > 255) {
        return error(400, "Bad Request", "El nombre es obligatorio; revisa la longitud de los campos del cine");
      }
      try (Connection connection = DatabaseConnection.open(); PreparedStatement q = connection.prepareStatement("""
          UPDATE cinemas SET name = ?, department = ?, province = ?, district = ?, address = ?
          WHERE id = ? RETURNING id, name, department, province, district, address, phone, latitude, longitude
          """)) {
        q.setString(1, name); q.setString(2, optional(body.get("department")));
        q.setString(3, optional(body.get("province"))); q.setString(4, optional(body.get("district")));
        q.setString(5, optional(body.get("address"))); q.setLong(6, id); q.setQueryTimeout(15);
        try (ResultSet row = q.executeQuery()) {
          if (!row.next()) return error(404, "Not Found", "No existe el cine indicado");
          Map<String, Object> cinema = new HashMap<>();
          cinema.put("id", row.getLong("id")); cinema.put("name", row.getString("name"));
          cinema.put("department", row.getString("department")); cinema.put("province", row.getString("province"));
          cinema.put("district", row.getString("district")); cinema.put("address", row.getString("address"));
          cinema.put("phone", row.getString("phone")); cinema.put("latitude", row.getBigDecimal("latitude"));
          cinema.put("longitude", row.getBigDecimal("longitude"));
          return response(200, JSON.writeValueAsString(cinema));
        }
      }
    } catch (Exception e) {
      if (e instanceof IllegalArgumentException || e instanceof com.fasterxml.jackson.core.JsonProcessingException)
        return error(400, "Bad Request", "La solicitud no contiene datos válidos");
      context.getLogger().log("Error editando cine: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo editar el cine");
    }
  }
  private static Map<String,Object> parseBody(Map<String,Object> event)throws Exception{Object b=event.get("body");if(b instanceof Map<?,?>m)return JSON.convertValue(m,new TypeReference<>(){});if(!(b instanceof String s)||s.isBlank())throw new IllegalArgumentException();if(Boolean.TRUE.equals(event.get("isBase64Encoded")))s=new String(java.util.Base64.getDecoder().decode(s),java.nio.charset.StandardCharsets.UTF_8);return JSON.readValue(s,new TypeReference<>(){});}
  private static String text(Object v){return v==null?"":v.toString().trim();}private static String optional(Object v){String s=text(v);return s.isBlank()?null:s;}private static int length(Map<String,Object>b,String k){return optional(b.get(k))==null?0:optional(b.get(k)).length();}
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

package com.cinemahub.cinemahub.lambda.auth;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin-only, read-only listing for the existing users table. */
public class ConsultarUsuariosAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try (Connection connection = DatabaseConnection.open(); PreparedStatement q = connection.prepareStatement(
        "SELECT id, first_name, last_name, email, phone, status, created_at FROM users ORDER BY id")) {
      q.setQueryTimeout(15);
      try (ResultSet rows = q.executeQuery()) {
        List<Map<String, Object>> result = new ArrayList<>();
        while (rows.next()) {
          Map<String, Object> user = new HashMap<>();
          user.put("id", rows.getLong("id")); user.put("firstName", rows.getString("first_name"));
          user.put("lastName", rows.getString("last_name")); user.put("email", rows.getString("email"));
          user.put("phone", rows.getString("phone")); user.put("status", rows.getString("status"));
          user.put("createdAt", rows.getTimestamp("created_at").toInstant().toString());
          result.add(user);
        }
        return response(200, JSON.writeValueAsString(result));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando usuarios: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron consultar los usuarios");
    }
  }
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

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

/** Admin-only, read-only listing for the existing roles table. */
public class ConsultarRolesAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try (Connection c = DatabaseConnection.open(); PreparedStatement q = c.prepareStatement("SELECT id, name, description FROM roles ORDER BY id")) {
      q.setQueryTimeout(15);
      try (ResultSet rows = q.executeQuery()) {
        List<Map<String,Object>> result = new ArrayList<>();
        while (rows.next()) {
          Map<String,Object> role = new HashMap<>(); role.put("id", rows.getLong("id"));
          role.put("name", rows.getString("name")); role.put("description", rows.getString("description")); result.add(role);
        }
        return response(200, JSON.writeValueAsString(result));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando roles: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron consultar los roles");
    }
  }
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

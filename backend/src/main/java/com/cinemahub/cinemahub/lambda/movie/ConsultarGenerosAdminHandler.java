package com.cinemahub.cinemahub.lambda.movie;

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

public class ConsultarGenerosAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return response(403, errorBody(403, "Forbidden", "Se requiere el rol ADMIN"));
    try (Connection c = DatabaseConnection.open(); PreparedStatement q = c.prepareStatement("SELECT id, name FROM genres ORDER BY name")) {
      q.setQueryTimeout(15);
      try (ResultSet rows = q.executeQuery()) {
        List<Map<String,Object>> result = new ArrayList<>();
        while (rows.next()) { Map<String,Object> item = new HashMap<>(); item.put("id", rows.getLong("id")); item.put("name", rows.getString("name")); result.add(item); }
        return response(200, JSON.writeValueAsString(result));
      }
    } catch (Exception e) {
      context.getLogger().log("Error consultando géneros: " + e.getClass().getSimpleName());
      return response(500, errorBody(500, "Internal Server Error", "No se pudieron cargar los géneros"));
    }
  }
  private static String errorBody(int s, String t, String m) { try { return JSON.writeValueAsString(Map.of("timestamp", Instant.now().toString(), "status", s, "error", t, "message", m)); } catch (Exception e) { return "{}"; } }
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

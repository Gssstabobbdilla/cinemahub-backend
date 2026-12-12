package com.cinemahub.cinemahub.lambda.auth;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.databind.ObjectMapper;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AdminListGroupsForUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.ListUsersRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserType;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Admin-only, read-only role assignments for a user in the existing user_roles table. */
public class ConsultarRolesUsuarioAdminHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final CognitoIdentityProviderClient COGNITO = CognitoIdentityProviderClient.create();
  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    try {
      Object raw = event.get("pathParameters");
      if (!(raw instanceof Map<?,?> params)) throw new IllegalArgumentException();
      long userId = Long.parseLong(String.valueOf(params.get("userId")));
      if (userId < 1) throw new IllegalArgumentException();
      String email;
      try (Connection c = DatabaseConnection.open(); PreparedStatement q = c.prepareStatement("SELECT email FROM users WHERE id = ?")) {
        q.setLong(1, userId); q.setQueryTimeout(15);
        try (ResultSet rows = q.executeQuery()) {
          if (!rows.next()) return error(404, "Not Found", "No se encontró el usuario");
          email = rows.getString("email");
        }
      }
      String poolId = System.getenv("COGNITO_USER_POOL_ID");
      if (poolId == null || poolId.isBlank()) throw new IllegalStateException("Falta COGNITO_USER_POOL_ID");
      String filter = "email = \"" + email.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
      List<UserType> cognitoUsers = COGNITO.listUsers(ListUsersRequest.builder().userPoolId(poolId).filter(filter).limit(2).build()).users();
      if (cognitoUsers.size() != 1) return error(502, "Bad Gateway", "No se pudo vincular el usuario con Cognito");
      String username = cognitoUsers.get(0).username();
      List<String> groupNames = COGNITO.adminListGroupsForUser(AdminListGroupsForUserRequest.builder()
          .userPoolId(poolId).username(username).build()).groups().stream().map(g -> g.groupName().toUpperCase()).toList();
      List<Map<String,Object>> result = new java.util.ArrayList<>();
      try (Connection c = DatabaseConnection.open(); PreparedStatement q = c.prepareStatement("SELECT id,name,description FROM roles ORDER BY id")) {
        q.setQueryTimeout(15);
        try (ResultSet rows = q.executeQuery()) {
          while(rows.next()) {
            String roleName = rows.getString("name");
            String groupName = roleName.startsWith("ROLE_") ? roleName.substring(5) : roleName;
            if (groupNames.contains(groupName.toUpperCase())) {
              Map<String,Object> role = new java.util.HashMap<>(); role.put("id", rows.getLong("id"));
              role.put("name", roleName); role.put("description", rows.getString("description")); result.add(role);
            }
          }
        }
      }
      return response(200, JSON.writeValueAsString(result));
    } catch (IllegalArgumentException e) { return error(400, "Bad Request", "El usuario indicado no es válido"); }
    catch (Exception e) {
      context.getLogger().log("Error consultando roles del usuario: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron consultar los roles del usuario");
    }
  }
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

package com.cinemahub.cinemahub.lambda.promotion;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.cinemahub.cinemahub.lambda.shared.CognitoClaims;
import com.cinemahub.cinemahub.lambda.shared.DatabaseConnection;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Admin promotion and coupon endpoints, reusing the existing database schema. */
public class AdministrarPromocionesHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

  @Override public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    if (!CognitoClaims.isAdmin(event)) return error(403, "Forbidden", "Se requiere el rol ADMIN");
    String route = String.valueOf(event == null ? "" : event.get("routeKey"));
    try (Connection c = DatabaseConnection.open()) {
      return switch (route) {
        case "GET /promotions" -> list(c, statusFilter(event));
        case "POST /promotions" -> createPromotion(c, event);
        case "PATCH /promotions/{id}/status" -> changeStatus(c, event);
        case "GET /promotions/{promotionId}/coupons" -> listCoupons(c, pathId(event, "promotionId"));
        case "POST /promotions/{promotionId}/coupons" -> createCoupon(c, event);
        default -> error(404, "Not Found", "Ruta no encontrada");
      };
    } catch (IllegalArgumentException | java.time.DateTimeException e) { return error(400, "Bad Request", "Revisa los datos enviados"); }
    catch (SQLException e) {
      if ("23505".equals(e.getSQLState())) return error(409, "Conflict", "El código de cupón ya existe");
      if ("23503".equals(e.getSQLState())) return error(404, "Not Found", "No se encontró la promoción");
      context.getLogger().log("Error administrando promociones: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron administrar las promociones");
    } catch (Exception e) {
      context.getLogger().log("Error administrando promociones: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudieron administrar las promociones");
    }
  }

  private Map<String,Object> list(Connection c, String status) throws Exception {
    if (!List.of("ACTIVE", "INACTIVE", "EXPIRED").contains(status)) throw new IllegalArgumentException();
    List<Map<String,Object>> result = new ArrayList<>();
    try (PreparedStatement q=c.prepareStatement("SELECT id,title,description,discount_percentage,start_date,end_date,status FROM promotions WHERE status=? ORDER BY start_date DESC,id DESC")) {
      q.setString(1,status);q.setQueryTimeout(15);
      try(ResultSet rows=q.executeQuery()){while(rows.next())result.add(promotion(rows));}
    }
    return response(200,JSON.writeValueAsString(result));
  }

  private Map<String,Object> createPromotion(Connection c, Map<String,Object> event) throws Exception {
    Map<String,Object> b=body(event); String title=text(b.get("title"));
    BigDecimal discount=new BigDecimal(String.valueOf(b.get("discountPercentage")));
    LocalDate start=LocalDate.parse(String.valueOf(b.get("startDate"))), end=LocalDate.parse(String.valueOf(b.get("endDate")));
    if(title.isBlank()||title.length()>150||discount.signum()<0||discount.compareTo(new BigDecimal("100"))>0||discount.scale()>2||end.isBefore(start)) throw new IllegalArgumentException();
    try(PreparedStatement q=c.prepareStatement("INSERT INTO promotions(title,discount_percentage,start_date,end_date,status) VALUES(?,?,?,?, 'ACTIVE') RETURNING id,title,description,discount_percentage,start_date,end_date,status")){
      q.setString(1,title);q.setBigDecimal(2,discount);q.setObject(3,start);q.setObject(4,end);q.setQueryTimeout(15);
      try(ResultSet r=q.executeQuery()){r.next();return response(201,JSON.writeValueAsString(promotion(r)));}
    }
  }

  private Map<String,Object> changeStatus(Connection c, Map<String,Object> event) throws Exception {
    long id=pathId(event,"id"); String status=text(body(event).get("status"));
    if(!List.of("ACTIVE","INACTIVE","EXPIRED").contains(status)) throw new IllegalArgumentException();
    try(PreparedStatement q=c.prepareStatement("UPDATE promotions SET status=? WHERE id=? RETURNING id,title,description,discount_percentage,start_date,end_date,status")){
      q.setString(1,status);q.setLong(2,id);q.setQueryTimeout(15);
      try(ResultSet r=q.executeQuery()){if(!r.next())return error(404,"Not Found","No se encontró la promoción");return response(200,JSON.writeValueAsString(promotion(r)));}
    }
  }

  private Map<String,Object> listCoupons(Connection c,long promotionId) throws Exception {
    List<Map<String,Object>> result=new ArrayList<>();
    try(PreparedStatement q=c.prepareStatement("SELECT id,promotion_id,code,discount_percentage,expires_at FROM coupons WHERE promotion_id=? ORDER BY id DESC")){
      q.setLong(1,promotionId);q.setQueryTimeout(15);
      try(ResultSet rows=q.executeQuery()){while(rows.next())result.add(coupon(rows));}
    }
    return response(200,JSON.writeValueAsString(result));
  }

  private Map<String,Object> createCoupon(Connection c,Map<String,Object> event) throws Exception {
    long promotionId=pathId(event,"promotionId");Map<String,Object>b=body(event);
    String code=text(b.get("code")).toUpperCase(java.util.Locale.ROOT);
    BigDecimal discount=new BigDecimal(String.valueOf(b.get("discountPercentage")));
    OffsetDateTime expires=OffsetDateTime.parse(String.valueOf(b.get("expiresAt")));
    if(code.isBlank()||code.length()>50||discount.signum()<0||discount.compareTo(new BigDecimal("100"))>0||discount.scale()>2||!expires.isAfter(OffsetDateTime.now())) throw new IllegalArgumentException();
    try(PreparedStatement q=c.prepareStatement("INSERT INTO coupons(promotion_id,code,discount_percentage,expires_at) VALUES(?,?,?,?) RETURNING id,promotion_id,code,discount_percentage,expires_at")){
      q.setLong(1,promotionId);q.setString(2,code);q.setBigDecimal(3,discount);q.setObject(4,expires);q.setQueryTimeout(15);
      try(ResultSet r=q.executeQuery()){r.next();return response(201,JSON.writeValueAsString(coupon(r)));}
    }
  }

  private Map<String,Object> promotion(ResultSet r)throws SQLException{
    Map<String,Object>x=new HashMap<>();x.put("id",r.getLong("id"));x.put("title",r.getString("title"));x.put("description",r.getString("description"));x.put("discountPercentage",r.getBigDecimal("discount_percentage"));x.put("startDate",r.getDate("start_date").toLocalDate().toString());x.put("endDate",r.getDate("end_date").toLocalDate().toString());x.put("status",r.getString("status"));return x;
  }
  private Map<String,Object> coupon(ResultSet r)throws SQLException{
    Map<String,Object>x=new HashMap<>();x.put("id",r.getLong("id"));x.put("promotionId",r.getLong("promotion_id"));x.put("code",r.getString("code"));x.put("discountPercentage",r.getBigDecimal("discount_percentage"));x.put("expiresAt",r.getObject("expires_at",OffsetDateTime.class).toString());return x;
  }
  private String statusFilter(Map<String,Object> event){Object raw=event==null?null:event.get("queryStringParameters");if(raw instanceof Map<?,?> q&&q.get("status")!=null)return String.valueOf(q.get("status")).toUpperCase(java.util.Locale.ROOT);return "ACTIVE";}
  private Map<String,Object> body(Map<String,Object> event)throws Exception{Object raw=event==null?null:event.get("body");if(!(raw instanceof String s))throw new IllegalArgumentException();Map<String,Object>b=JSON.readValue(s,new TypeReference<>(){});if(b==null)throw new IllegalArgumentException();return b;}
  private long pathId(Map<String,Object> event,String key){Object raw=event==null?null:event.get("pathParameters");if(!(raw instanceof Map<?,?>p))throw new IllegalArgumentException();long id=Long.parseLong(String.valueOf(p.get(key)));if(id<1)throw new IllegalArgumentException();return id;}
  private String text(Object raw){return raw==null?"":raw.toString().trim();}
  private static Map<String,Object> error(int s,String t,String m){try{return response(s,JSON.writeValueAsString(Map.of("timestamp",Instant.now().toString(),"status",s,"error",t,"message",m)));}catch(Exception e){return response(500,"{}");}}
  private static Map<String,Object> response(int s,String b){return Map.of("statusCode",s,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",b);}
}

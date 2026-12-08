package com.cinemahub.cinemahub.lambda.order;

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
import java.time.OffsetDateTime;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class RealizarPagoHandler implements RequestHandler<Map<String,Object>,Map<String,Object>> {
  private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();

  @Override public Map<String,Object> handleRequest(Map<String,Object> event, Context context) {
    long orderId;
    String method;
    try {
      Object rawId = pathParameters(event).get("orderId");
      orderId = Long.parseLong(String.valueOf(rawId));
      if (orderId <= 0) throw new IllegalArgumentException();
      Map<String,Object> body = JSON.readValue(String.valueOf(event.get("body")), new TypeReference<>() {});
      method = String.valueOf(body.getOrDefault("paymentMethod", "")).trim();
      if (method.isBlank() || method.length() > 30) throw new IllegalArgumentException();
    } catch (Exception e) {
      return error(400, "Bad Request", "orderId y paymentMethod son obligatorios");
    }
    Map<?,?> claims = jwtClaims(event);
    String email = CognitoClaims.verifiedEmail(claims);
    if (email == null) return error(401, "Unauthorized", "Debes iniciar sesión");
    boolean approved;
    String outcome = System.getenv().getOrDefault("PAYMENT_SIMULATION_OUTCOME", "APPROVED").trim();
    if ("APPROVED".equalsIgnoreCase(outcome)) approved = true;
    else if ("REJECTED".equalsIgnoreCase(outcome)) approved = false;
    else return error(500, "Internal Server Error", "Configuración de simulación de pago inválida");

    try (Connection c = DatabaseConnection.open()) {
      c.setAutoCommit(false);
      try {
        Long userId = findUserId(c, email);
        if (userId == null) return rollbackError(c, 404, "Not Found", "User no encontrado");
        PaymentOrder order = lockOrder(c, orderId);
        if (order == null) return rollbackError(c, 404, "Not Found", "Orden no encontrada");
        if (userId.longValue() != order.userId()) return rollbackError(c, 403, "Forbidden", "No tienes permiso para pagar esta orden");
        if ("PENDING".equals(order.reservationStatus()) && !order.expiresAt().isAfter(OffsetDateTime.now())) {
          expireReservation(c, orderId, order.reservationId());
          c.commit();
          return error(409, "Conflict", "La reserva expiró; no se puede procesar el pago");
        }
        if ("EXPIRED".equals(order.reservationStatus())) {
          expireReservation(c, orderId, order.reservationId());
          c.commit();
          return error(409, "Conflict", "La reserva expiró; no se puede procesar el pago");
        }
        if (!"PENDING".equals(order.reservationStatus())) return rollbackError(c, 409, "Conflict", "La reserva ya no está pendiente");
        if (!"PENDING".equals(order.status())) return rollbackError(c, 409, "Conflict", "Solo se puede pagar una orden PENDING");
        String status = approved ? "APPROVED" : "REJECTED";
        OffsetDateTime now = approved ? OffsetDateTime.now() : null;
        String transaction = "SIM-" + UUID.randomUUID();
        long paymentId;
        try (PreparedStatement s = c.prepareStatement("INSERT INTO payments(order_id,payment_method,transaction_code,amount,status,paid_at) VALUES (?,?,?,?,?,?) RETURNING id")) {
          s.setLong(1, orderId); s.setString(2, method); s.setString(3, transaction); s.setBigDecimal(4, order.total());
          s.setString(5, status); s.setObject(6, now); s.setQueryTimeout(10);
          try (ResultSet r = s.executeQuery()) { r.next(); paymentId = r.getLong(1); }
        }
        if (approved) {
          try (PreparedStatement s = c.prepareStatement("UPDATE orders SET status='PAID', purchased_at=? WHERE id=?")) {
            s.setObject(1, now); s.setLong(2, orderId); s.executeUpdate();
          }
          try (PreparedStatement s = c.prepareStatement("UPDATE reservations SET status='CONFIRMED' WHERE id=?")) {
            s.setLong(1, order.reservationId()); s.executeUpdate();
          }
          try (PreparedStatement s = c.prepareStatement("INSERT INTO notifications(user_id,title,message) VALUES (?, 'Pago aprobado', ?)")) {
            s.setLong(1, userId); s.setString(2, "Tu pago de S/ " + order.total() + " fue aprobado. Ya podés retirar tus entradas."); s.executeUpdate();
          }
          int points = order.total().setScale(0, RoundingMode.DOWN).intValue();
          if (points > 0) awardMembershipPoints(c, userId, points);
        }
        c.commit();
        Map<String,Object> response = new HashMap<>();
        response.put("id", paymentId); response.put("orderId", orderId); response.put("paymentMethod", method);
        response.put("transactionCode", transaction); response.put("amount", order.total()); response.put("status", status);
        response.put("paidAt", now == null ? null : now.toString());
        return response(201, JSON.writeValueAsString(response));
      } catch (Exception e) {
        try { c.rollback(); } catch (Exception ignored) { }
        throw e;
      }
    } catch (Exception e) {
      context.getLogger().log("Error registrando pago simulado: " + e.getClass().getSimpleName());
      return error(500, "Internal Server Error", "No se pudo registrar el pago");
    }
  }

  private Map<String,Object> pathParameters(Map<String,Object> event) {
    Object raw = event.get("pathParameters"); if (!(raw instanceof Map<?,?> params)) return Map.of();
    Map<String,Object> result = new HashMap<>(); params.forEach((k,v) -> { if (k != null) result.put(k.toString(), v); }); return result;
  }
  private Map<?,?> jwtClaims(Map<String,Object> event) {
    Object rc = event.get("requestContext"); if (!(rc instanceof Map<?,?> context)) return null;
    Object auth = context.get("authorizer"); if (!(auth instanceof Map<?,?> authorizer)) return null;
    Object jwt = authorizer.get("jwt"); if (!(jwt instanceof Map<?,?> token)) return null;
    Object claims = token.get("claims"); return claims instanceof Map<?,?> values ? values : null;
  }
  private Long findUserId(Connection c, String email) throws Exception {
    try (PreparedStatement s = c.prepareStatement("SELECT id FROM users WHERE lower(email)=lower(?)")) {
      s.setString(1,email); s.setQueryTimeout(10); try (ResultSet r=s.executeQuery()) { return r.next()?r.getLong(1):null; }
    }
  }
  private PaymentOrder lockOrder(Connection c, long id) throws Exception {
    String sql = "SELECT o.reservation_id,o.total,o.status,r.user_id,r.status AS reservation_status,r.expires_at "
        + "FROM orders o JOIN reservations r ON r.id=o.reservation_id WHERE o.id=? FOR UPDATE OF o,r";
    try (PreparedStatement s=c.prepareStatement(sql)) { s.setLong(1,id); s.setQueryTimeout(10); try (ResultSet r=s.executeQuery()) {
      return r.next()?new PaymentOrder(r.getLong("reservation_id"),r.getBigDecimal("total"),r.getString("status"),
          r.getLong("user_id"),r.getString("reservation_status"),r.getObject("expires_at",OffsetDateTime.class)):null;
    }}
  }
  private void expireReservation(Connection c, long orderId, long reservationId) throws Exception {
    try (PreparedStatement s=c.prepareStatement("UPDATE reservations SET status='EXPIRED' WHERE id=? AND status='PENDING'")) {
      s.setLong(1,reservationId); s.executeUpdate();
    }
    try (PreparedStatement s=c.prepareStatement("DELETE FROM reservation_seats WHERE reservation_id=?")) {
      s.setLong(1,reservationId); s.executeUpdate();
    }
    try (PreparedStatement s=c.prepareStatement("UPDATE orders SET status='CANCELLED' WHERE id=? AND status='PENDING'")) {
      s.setLong(1,orderId); s.executeUpdate();
    }
  }
  private void awardMembershipPoints(Connection c, long userId, int points) throws Exception {
    Long membershipId = null;
    try (PreparedStatement s=c.prepareStatement("SELECT id FROM memberships WHERE user_id=? FOR UPDATE")) {
      s.setLong(1,userId); s.setQueryTimeout(10); try (ResultSet r=s.executeQuery()) { if (r.next()) membershipId=r.getLong(1); }
    }
    if (membershipId == null) return;
    try (PreparedStatement s=c.prepareStatement("UPDATE memberships SET points=points+? WHERE id=?")) {
      s.setInt(1,points); s.setLong(2,membershipId); s.executeUpdate();
    }
    try (PreparedStatement s=c.prepareStatement("INSERT INTO point_history(membership_id,points,reason) VALUES (?,?,?)")) {
      s.setLong(1,membershipId); s.setInt(2,points); s.setString(3,"Compra orden pagada"); s.executeUpdate();
    }
  }
  private Map<String,Object> rollbackError(Connection c,int code,String type,String message) { try { c.rollback(); } catch(Exception ignored){} return error(code,type,message); }
  private static Map<String,Object> error(int code,String type,String message) {
    try { return response(code,JSON.writeValueAsString(Map.of("status",code,"error",type,"message",message))); }
    catch(Exception e) { return response(500,"{\"status\":500}"); }
  }
  private static Map<String,Object> response(int code,String body) {
    return Map.of("statusCode",code,"headers",Map.of("content-type","application/json; charset=utf-8"),"isBase64Encoded",false,"body",body);
  }
  private record PaymentOrder(long reservationId, BigDecimal total, String status, long userId,
      String reservationStatus, OffsetDateTime expiresAt) {}
}

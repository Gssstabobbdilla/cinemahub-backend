package com.cinemahub.cinemahub.lambda.reservation;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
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
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** Scheduled worker that expires overdue reservations and frees their held seats. */
public class ExpirarReservasHandler implements RequestHandler<Map<String,Object>,Map<String,Object>> {
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final int BATCH_SIZE = 100;
  private static final int MAX_BATCHES_PER_INVOCATION = 10;

  @Override public Map<String,Object> handleRequest(Map<String,Object> event, Context context) {
    int expiredCount = 0;
    int batches = 0;
    try (Connection c = DatabaseConnection.open()) {
      c.setAutoCommit(false);
      for (; batches < MAX_BATCHES_PER_INVOCATION; batches++) {
        try {
          List<Long> ids = lockOverdue(c);
          if (ids.isEmpty()) {
            c.commit();
            break;
          }
          markExpired(c, ids);
          releaseSeats(c, ids);
          c.commit();
          expiredCount += ids.size();
        } catch (Exception e) {
          try { c.rollback(); } catch (Exception ignored) { }
          throw e;
        }
      }
      context.getLogger().log("Reservas expiradas: " + expiredCount + "; lotes: " + batches);
      Map<String,Object> result = new HashMap<>();
      result.put("expiredCount", expiredCount);
      result.put("batches", batches);
      result.put("processedAt", Instant.now().toString());
      return response(200, JSON.writeValueAsString(result));
    } catch (Exception e) {
      context.getLogger().log("Error expirando reservas: " + e.getClass().getSimpleName());
      throw new IllegalStateException("No se pudieron expirar las reservas", e);
    }
  }

  private List<Long> lockOverdue(Connection c) throws Exception {
    String sql = "SELECT id FROM reservations WHERE status='PENDING' AND expires_at <= now() "
        + "ORDER BY expires_at,id LIMIT ? FOR UPDATE SKIP LOCKED";
    try (PreparedStatement s=c.prepareStatement(sql)) {
      s.setInt(1,BATCH_SIZE); s.setQueryTimeout(10);
      try (ResultSet r=s.executeQuery()) {
        List<Long> ids = new ArrayList<>();
        while (r.next()) ids.add(r.getLong("id"));
        return ids;
      }
    }
  }

  private void markExpired(Connection c, List<Long> ids) throws Exception {
    String sql = "UPDATE reservations SET status='EXPIRED' WHERE id IN (" + placeholders(ids.size()) + ") AND status='PENDING'";
    try (PreparedStatement s=c.prepareStatement(sql)) {
      bindIds(s,ids); s.setQueryTimeout(10); s.executeUpdate();
    }
  }

  private void releaseSeats(Connection c, List<Long> ids) throws Exception {
    String sql = "DELETE FROM reservation_seats WHERE reservation_id IN (" + placeholders(ids.size()) + ")";
    try (PreparedStatement s=c.prepareStatement(sql)) {
      bindIds(s,ids); s.setQueryTimeout(10); s.executeUpdate();
    }
  }

  private String placeholders(int count) {
    return IntStream.range(0,count).mapToObj(i -> "?").collect(Collectors.joining(","));
  }
  private void bindIds(PreparedStatement s,List<Long> ids) throws Exception {
    for (int i=0;i<ids.size();i++) s.setLong(i+1,ids.get(i));
  }
  private static Map<String,Object> error(int status,String type,String message) {
    try { return response(status,JSON.writeValueAsString(Map.of("status",status,"error",type,"message",message))); }
    catch(Exception e) { return response(500,"{\"status\":500}"); }
  }
  private static Map<String,Object> response(int status,String body) {
    return Map.of("statusCode",status,"headers",Map.of("content-type","application/json; charset=utf-8"),
        "isBase64Encoded",false,"body",body);
  }
}

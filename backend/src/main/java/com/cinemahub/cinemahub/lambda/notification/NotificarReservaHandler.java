package com.cinemahub.cinemahub.lambda.notification;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.sesv2.SesV2Client;
import software.amazon.awssdk.services.sesv2.model.Body;
import software.amazon.awssdk.services.sesv2.model.Content;
import software.amazon.awssdk.services.sesv2.model.Destination;
import software.amazon.awssdk.services.sesv2.model.EmailContent;
import software.amazon.awssdk.services.sesv2.model.Message;
import software.amazon.awssdk.services.sesv2.model.SendEmailRequest;

/** Sends the customer a receipt that their reservation is pending payment. */
public class NotificarReservaHandler implements RequestHandler<Map<String, Object>, Map<String, Object>> {
  private static final ObjectMapper JSON = new ObjectMapper().findAndRegisterModules();
  private static final SesV2Client SES = SesV2Client.create();

  @Override
  public Map<String, Object> handleRequest(Map<String, Object> event, Context context) {
    Object rawRecords = event == null ? null : event.get("Records");
    if (!(rawRecords instanceof List<?> records)) {
      return Map.of("batchItemFailures", List.of());
    }

    List<Map<String, String>> failures = new ArrayList<>();
    for (Object rawRecord : records) {
      if (!(rawRecord instanceof Map<?, ?> record)) continue;
      String messageId = string(record.get("messageId"));
      try {
        String body = string(record.get("body"));
        Map<String, Object> notification = JSON.readValue(body, new TypeReference<>() {});
        sendReservationNotice(notification);
      } catch (Exception e) {
        context.getLogger().log("Error enviando aviso de reserva: " + e.getClass().getSimpleName());
        if (!messageId.isBlank()) failures.add(Map.of("itemIdentifier", messageId));
      }
    }
    return Map.of("batchItemFailures", failures);
  }

  private void sendReservationNotice(Map<String, Object> notification) {
    if (!Boolean.parseBoolean(System.getenv("NOTIFICATIONS_ENABLED"))) {
      return;
    }
    String eventType = string(notification.get("eventType"));
    String recipient = string(notification.get("recipient"));
    String sender = System.getenv("SES_FROM_EMAIL");
    if (!"RESERVATION_CREATED".equals(eventType)
        || recipient.isBlank()
        || sender == null
        || sender.isBlank()) {
      throw new IllegalArgumentException("Evento o destinatario de notificación inválido");
    }

    String reservationId = string(notification.get("reservationId"));
    String expiresAt = string(notification.get("expiresAt"));
    String text = "Registramos tu reserva #" + reservationId
        + ". Su estado es pendiente de pago y vence el " + expiresAt
        + ". Si ya realizaste el pago, espera la confirmación correspondiente.";

    SES.sendEmail(SendEmailRequest.builder()
        .fromEmailAddress(sender)
        .destination(Destination.builder().toAddresses(recipient).build())
        .content(EmailContent.builder()
            .simple(Message.builder()
                .subject(Content.builder().data("Recibimos tu reserva en CinemaHub").build())
                .body(Body.builder().text(Content.builder().data(text).build()).build())
                .build())
            .build())
        .build());
  }

  private String string(Object value) {
    return value == null ? "" : value.toString().trim();
  }
}

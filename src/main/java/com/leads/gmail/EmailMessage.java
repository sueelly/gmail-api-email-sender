package com.leads.gmail;

import java.util.List;
import java.util.Map;

public record EmailMessage(
    List<String> to,
    List<String> cc,
    List<String> bcc,
    String from,
    String subject,
    String text,
    String html,
    String replyTo,
    Map<String, String> headers) {

  public EmailMessage {
    to = immutableList(to);
    cc = immutableList(cc);
    bcc = immutableList(bcc);
    headers = headers == null ? Map.of() : Map.copyOf(headers);
  }

  public EmailMessage withDefaultFrom(String defaultFrom) {
    if (from != null && !from.isBlank()) {
      return this;
    }

    return new EmailMessage(to, cc, bcc, defaultFrom, subject, text, html, replyTo, headers);
  }

  private static List<String> immutableList(List<String> value) {
    if (value == null) {
      return List.of();
    }

    return List.copyOf(value);
  }
}

package com.leads.gmail;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GmailMailer {
  public static final String GMAIL_SEND_SCOPE = "https://www.googleapis.com/auth/gmail.send";
  private static final URI SEND_ENDPOINT =
      URI.create("https://gmail.googleapis.com/gmail/v1/users/me/messages/send");
  private static final SecureRandom RANDOM = new SecureRandom();

  private final GmailConfig config;
  private final OAuth2Client oauth2Client;
  private final HttpClient httpClient;

  public GmailMailer(GmailConfig config) {
    this(config, new OAuth2Client(), HttpClient.newHttpClient());
  }

  public GmailMailer(GmailConfig config, OAuth2Client oauth2Client, HttpClient httpClient) {
    this.config = config;
    this.oauth2Client = oauth2Client;
    this.httpClient = httpClient;
  }

  public SendResult send(EmailMessage message) throws IOException, InterruptedException {
    EmailMessage resolved = message.withDefaultFrom(config.from());
    String raw = createRawMessage(resolved);
    OAuth2Client.TokenResponse token = oauth2Client.refreshAccessToken(config);

    HttpRequest request = HttpRequest.newBuilder(SEND_ENDPOINT)
        .header("Authorization", "Bearer " + token.accessToken())
        .header("Content-Type", "application/json; charset=UTF-8")
        .POST(HttpRequest.BodyPublishers.ofString("{\"raw\":" + SimpleJson.quote(raw) + "}"))
        .build();

    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new IOException("Gmail send failed with HTTP " + response.statusCode() + ": " + response.body());
    }

    Map<String, Object> body = SimpleJson.asObject(SimpleJson.parse(response.body()));
    return new SendResult(stringValue(body.get("id")), stringValue(body.get("threadId")), raw);
  }

  public static String createRawMessage(EmailMessage message) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(createMimeMessage(message).getBytes(StandardCharsets.UTF_8));
  }

  public static String createMimeMessage(EmailMessage message) {
    if (message.to().isEmpty()) {
      throw new IllegalArgumentException("Email \"to\" is required.");
    }
    if (isBlank(message.from())) {
      throw new IllegalArgumentException("Email \"from\" is required.");
    }
    if (isBlank(message.subject())) {
      throw new IllegalArgumentException("Email \"subject\" is required.");
    }
    if (isBlank(message.text()) && isBlank(message.html())) {
      throw new IllegalArgumentException("Email requires either \"text\" or \"html\" content.");
    }

    assertSafeHeader("Subject", message.subject());

    List<Map.Entry<String, String>> headers = new ArrayList<>();
    headers.add(Map.entry("From", joinRecipients(List.of(message.from()))));
    headers.add(Map.entry("To", joinRecipients(message.to())));
    if (!message.cc().isEmpty()) {
      headers.add(Map.entry("Cc", joinRecipients(message.cc())));
    }
    if (!message.bcc().isEmpty()) {
      headers.add(Map.entry("Bcc", joinRecipients(message.bcc())));
    }
    if (!isBlank(message.replyTo())) {
      headers.add(Map.entry("Reply-To", message.replyTo()));
    }
    headers.add(Map.entry("Subject", encodeHeader(message.subject())));
    headers.add(Map.entry("MIME-Version", "1.0"));

    for (Map.Entry<String, String> header : message.headers().entrySet()) {
      headers.add(Map.entry(header.getKey(), header.getValue()));
    }

    StringBuilder builder = new StringBuilder();
    for (Map.Entry<String, String> header : headers) {
      assertSafeHeader(header.getKey(), header.getValue());
      builder.append(header.getKey()).append(": ").append(header.getValue()).append("\r\n");
    }

    builder.append(createBody(message.text(), message.html()));
    return builder.toString();
  }

  private static String createBody(String text, String html) {
    if (!isBlank(text) && !isBlank(html)) {
      return createMultipartAlternativeBody(text, html);
    }

    String contentType = isBlank(html) ? "text/plain" : "text/html";
    String body = isBlank(html) ? text : html;

    return String.join("\r\n",
        "Content-Type: " + contentType + "; charset=\"UTF-8\"",
        "Content-Transfer-Encoding: base64",
        "",
        wrapBase64(Base64.getEncoder().encodeToString(body.getBytes(StandardCharsets.UTF_8))));
  }

  private static String createMultipartAlternativeBody(String text, String html) {
    String boundary = "gmail-api-boundary-" + randomHex(12);

    return String.join("\r\n",
        "Content-Type: multipart/alternative; boundary=\"" + boundary + "\"",
        "",
        "--" + boundary,
        "Content-Type: text/plain; charset=\"UTF-8\"",
        "Content-Transfer-Encoding: base64",
        "",
        wrapBase64(Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8))),
        "--" + boundary,
        "Content-Type: text/html; charset=\"UTF-8\"",
        "Content-Transfer-Encoding: base64",
        "",
        wrapBase64(Base64.getEncoder().encodeToString(html.getBytes(StandardCharsets.UTF_8))),
        "--" + boundary + "--",
        "");
  }

  private static String joinRecipients(List<String> recipients) {
    return String.join(", ", recipients.stream().map(String::trim).filter(value -> !value.isBlank()).toList());
  }

  private static String encodeHeader(String value) {
    if (StandardCharsets.US_ASCII.newEncoder().canEncode(value)) {
      return value;
    }

    return "=?UTF-8?B?" + Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)) + "?=";
  }

  private static void assertSafeHeader(String key, String value) {
    if (!key.matches("[A-Za-z0-9-]+")) {
      throw new IllegalArgumentException("Invalid email header name: " + key);
    }
    if (value != null && (value.contains("\r") || value.contains("\n"))) {
      throw new IllegalArgumentException("Invalid email header value for " + key + ": line breaks are not allowed.");
    }
  }

  private static String wrapBase64(String value) {
    StringBuilder wrapped = new StringBuilder();
    for (int start = 0; start < value.length(); start += 76) {
      int end = Math.min(start + 76, value.length());
      if (!wrapped.isEmpty()) {
        wrapped.append("\r\n");
      }
      wrapped.append(value, start, end);
    }
    return wrapped.toString();
  }

  private static String randomHex(int byteCount) {
    byte[] bytes = new byte[byteCount];
    RANDOM.nextBytes(bytes);

    StringBuilder hex = new StringBuilder(byteCount * 2);
    for (byte value : bytes) {
      hex.append(String.format("%02x", value));
    }
    return hex.toString();
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  public record SendResult(String id, String threadId, String raw) {}
}

package com.leads.gmail;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

public class OAuth2Client {
  private static final URI TOKEN_ENDPOINT = URI.create("https://oauth2.googleapis.com/token");
  private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";

  private final HttpClient httpClient;

  public OAuth2Client() {
    this(HttpClient.newHttpClient());
  }

  public OAuth2Client(HttpClient httpClient) {
    this.httpClient = httpClient;
  }

  public String buildAuthorizationUrl(GmailConfig config) {
    Map<String, String> query = new LinkedHashMap<>();
    query.put("access_type", "offline");
    query.put("prompt", "consent");
    query.put("scope", GmailMailer.GMAIL_SEND_SCOPE);
    query.put("response_type", "code");
    query.put("client_id", config.clientId());
    query.put("redirect_uri", config.redirectUri());
    return AUTH_ENDPOINT + "?" + formEncode(query);
  }

  public TokenResponse exchangeCode(GmailConfig config, String code) throws IOException, InterruptedException {
    if (code == null || code.isBlank()) {
      throw new IllegalArgumentException("OAuth authorization code is required.");
    }

    Map<String, String> form = new LinkedHashMap<>();
    form.put("code", code);
    form.put("client_id", config.clientId());
    form.put("client_secret", config.clientSecret());
    form.put("redirect_uri", config.redirectUri());
    form.put("grant_type", "authorization_code");
    return requestToken(form);
  }

  public TokenResponse refreshAccessToken(GmailConfig config) throws IOException, InterruptedException {
    if (config.refreshToken() == null || config.refreshToken().isBlank()) {
      throw new IllegalArgumentException("GMAIL_REFRESH_TOKEN is required to send email.");
    }

    Map<String, String> form = new LinkedHashMap<>();
    form.put("client_id", config.clientId());
    form.put("client_secret", config.clientSecret());
    form.put("refresh_token", config.refreshToken());
    form.put("grant_type", "refresh_token");
    return requestToken(form);
  }

  private TokenResponse requestToken(Map<String, String> form) throws IOException, InterruptedException {
    HttpRequest request = HttpRequest.newBuilder(TOKEN_ENDPOINT)
        .header("Content-Type", "application/x-www-form-urlencoded")
        .POST(HttpRequest.BodyPublishers.ofString(formEncode(form)))
        .build();

    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() < 200 || response.statusCode() >= 300) {
      throw new IOException("OAuth token request failed with HTTP " + response.statusCode() + ": " + response.body());
    }

    Map<String, Object> body = SimpleJson.asObject(SimpleJson.parse(response.body()));
    return new TokenResponse(
        stringValue(body.get("access_token")),
        stringValue(body.get("refresh_token")),
        stringValue(body.get("scope")),
        stringValue(body.get("token_type")),
        intValue(body.get("expires_in")));
  }

  private static String formEncode(Map<String, String> values) {
    StringBuilder builder = new StringBuilder();
    for (Map.Entry<String, String> entry : values.entrySet()) {
      if (!builder.isEmpty()) {
        builder.append('&');
      }
      builder
          .append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8))
          .append('=')
          .append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
    }
    return builder.toString();
  }

  private static String stringValue(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private static int intValue(Object value) {
    if (value instanceof Number number) {
      return number.intValue();
    }
    if (value == null) {
      return 0;
    }
    return Integer.parseInt(String.valueOf(value));
  }

  public record TokenResponse(
      String accessToken,
      String refreshToken,
      String scope,
      String tokenType,
      int expiresIn) {}
}

package com.leads.gmail;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public record GmailConfig(
    String clientId,
    String clientSecret,
    String redirectUri,
    String refreshToken,
    String from) {

  public static GmailConfig fromEnv(Map<String, String> env, boolean requireRefreshToken) {
    List<String> missing = new ArrayList<>();
    require(env, missing, "GMAIL_CLIENT_ID");
    require(env, missing, "GMAIL_CLIENT_SECRET");
    require(env, missing, "GMAIL_REDIRECT_URI");
    require(env, missing, "GMAIL_FROM");

    if (requireRefreshToken) {
      require(env, missing, "GMAIL_REFRESH_TOKEN");
    }

    if (!missing.isEmpty()) {
      throw new IllegalArgumentException("Missing Gmail environment variables: " + String.join(", ", missing));
    }

    return new GmailConfig(
        env.get("GMAIL_CLIENT_ID"),
        env.get("GMAIL_CLIENT_SECRET"),
        env.get("GMAIL_REDIRECT_URI"),
        env.get("GMAIL_REFRESH_TOKEN"),
        env.get("GMAIL_FROM"));
  }

  private static void require(Map<String, String> env, List<String> missing, String key) {
    String value = env.get(key);
    if (value == null || value.isBlank()) {
      missing.add(key);
    }
  }
}

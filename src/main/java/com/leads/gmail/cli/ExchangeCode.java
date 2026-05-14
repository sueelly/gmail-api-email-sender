package com.leads.gmail.cli;

import com.leads.gmail.GmailConfig;
import com.leads.gmail.OAuth2Client;

public class ExchangeCode {
  public static void main(String[] args) {
    if (args.length < 1 || args[0].isBlank()) {
      System.err.println("Usage: java -cp build/classes com.leads.gmail.cli.ExchangeCode \"AUTHORIZATION_CODE\"");
      System.exit(1);
    }

    try {
      GmailConfig config = GmailConfig.fromEnv(CliSupport.loadEnv(), false);
      OAuth2Client.TokenResponse tokens = new OAuth2Client().exchangeCode(config, args[0]);

      System.out.println("access_token=" + nullToEmpty(tokens.accessToken()));
      System.out.println("refresh_token=" + nullToEmpty(tokens.refreshToken()));
      System.out.println("scope=" + nullToEmpty(tokens.scope()));
      System.out.println("token_type=" + nullToEmpty(tokens.tokenType()));
      System.out.println("expires_in=" + tokens.expiresIn());

      if (tokens.refreshToken() == null || tokens.refreshToken().isBlank()) {
        System.err.println("No refresh_token returned. Re-run auth URL with prompt=consent or revoke app access and try again.");
      }
    } catch (Exception error) {
      String message = error.getMessage();
      System.err.println(error.getClass().getSimpleName() + (message == null ? "" : ": " + message));
      System.exit(1);
    }
  }

  private static String nullToEmpty(String value) {
    return value == null ? "" : value;
  }
}

package com.leads.gmail.cli;

import com.leads.gmail.GmailConfig;
import com.leads.gmail.OAuth2Client;

public class GenerateAuthUrl {
  public static void main(String[] args) {
    try {
      GmailConfig config = GmailConfig.fromEnv(CliSupport.loadEnv(), false);
      System.out.println(new OAuth2Client().buildAuthorizationUrl(config));
    } catch (Exception error) {
      System.err.println(error.getMessage());
      System.err.println("Fill GMAIL_CLIENT_ID, GMAIL_CLIENT_SECRET, GMAIL_REDIRECT_URI, and GMAIL_FROM in .env first.");
      System.exit(1);
    }
  }
}

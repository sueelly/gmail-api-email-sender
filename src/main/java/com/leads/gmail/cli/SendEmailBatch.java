package com.leads.gmail.cli;

import com.leads.gmail.BatchEmailLoader;
import com.leads.gmail.EmailMessage;
import com.leads.gmail.GmailConfig;
import com.leads.gmail.GmailMailer;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

public class SendEmailBatch {
  public static void main(String[] args) {
    if (args.length < 1) {
      System.err.println("Usage: java -cp build/classes com.leads.gmail.cli.SendEmailBatch examples/campaign.json [--dry-run]");
      System.exit(1);
    }

    boolean dryRun = CliSupport.hasArg(args, "--dry-run");

    try {
      Map<String, String> env = CliSupport.loadEnv();
      List<EmailMessage> messages = BatchEmailLoader.load(Path.of(args[0]));

      if (dryRun) {
        String defaultFrom = env.get("GMAIL_FROM");
        for (int index = 0; index < messages.size(); index++) {
          EmailMessage message = messages.get(index).withDefaultFrom(defaultFrom);
          System.out.println("----- message " + (index + 1) + " -----");
          System.out.println(GmailMailer.createMimeMessage(message));
        }
        return;
      }

      GmailConfig config = GmailConfig.fromEnv(env, true);
      GmailMailer mailer = new GmailMailer(config);

      for (int index = 0; index < messages.size(); index++) {
        EmailMessage message = messages.get(index);
        GmailMailer.SendResult result = mailer.send(message);
        System.out.printf(
            "sent message %d/%d: id=%s threadId=%s%n",
            index + 1,
            messages.size(),
            result.id(),
            result.threadId());
      }
    } catch (Exception error) {
      System.err.println(error.getMessage());
      System.exit(1);
    }
  }
}

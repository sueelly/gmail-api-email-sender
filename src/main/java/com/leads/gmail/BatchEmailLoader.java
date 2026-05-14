package com.leads.gmail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BatchEmailLoader {
  private BatchEmailLoader() {}

  public static List<EmailMessage> load(Path path) throws IOException {
    Object root = SimpleJson.parse(Files.readString(path));
    List<EmailMessage> messages = new ArrayList<>();

    if (root instanceof List<?> campaigns) {
      for (Object campaignNode : campaigns) {
        messages.addAll(loadCampaign(SimpleJson.asObject(campaignNode)));
      }
    } else {
      Map<String, Object> rootObject = SimpleJson.asObject(root);
      Object campaignsNode = rootObject.get("campaigns");

      if (campaignsNode instanceof List<?> campaigns) {
        for (Object campaignNode : campaigns) {
          messages.addAll(loadCampaign(SimpleJson.asObject(campaignNode)));
        }
      } else {
        messages.addAll(loadCampaign(rootObject));
      }
    }

    if (messages.isEmpty()) {
      throw new IllegalArgumentException("Batch JSON must contain at least one recipient or message.");
    }

    return messages;
  }

  private static List<EmailMessage> loadCampaign(Map<String, Object> campaign) {
    Map<String, Object> defaults = optionalObject(campaign.get("defaults"));
    List<EmailMessage> messages = new ArrayList<>();

    Object recipientsNode = campaign.get("recipients");
    if (recipientsNode instanceof List<?> recipients) {
      for (Object recipientNode : recipients) {
        Map<String, Object> recipient = SimpleJson.asObject(recipientNode);
        messages.add(fromTemplateRecipient(defaults, recipient));
      }
    }

    Object messagesNode = campaign.get("messages");
    if (messagesNode instanceof List<?> explicitMessages) {
      for (Object messageNode : explicitMessages) {
        Map<String, Object> message = SimpleJson.asObject(messageNode);
        messages.add(fromExplicitMessage(defaults, message));
      }
    }

    return messages;
  }

  private static EmailMessage fromTemplateRecipient(Map<String, Object> defaults, Map<String, Object> recipient) {
    Map<String, String> variables = variables(recipient.get("variables"));
    return buildMessage(defaults, recipient, variables);
  }

  private static EmailMessage fromExplicitMessage(Map<String, Object> defaults, Map<String, Object> message) {
    Map<String, String> variables = variables(message.get("variables"));
    return buildMessage(defaults, message, variables);
  }

  private static EmailMessage buildMessage(
      Map<String, Object> defaults,
      Map<String, Object> override,
      Map<String, String> variables) {
    return new EmailMessage(
        stringList(value("to", defaults, override), variables),
        stringList(value("cc", defaults, override), variables),
        stringList(value("bcc", defaults, override), variables),
        renderField(value("from", defaults, override), variables),
        renderField(value("subject", defaults, override), variables),
        renderField(value("text", defaults, override), variables),
        renderField(value("html", defaults, override), variables),
        renderField(value("replyTo", defaults, override), variables),
        stringMap(value("headers", defaults, override), variables));
  }

  private static Object value(String key, Map<String, Object> defaults, Map<String, Object> override) {
    if (override.containsKey(key)) {
      return override.get(key);
    }
    return defaults.get(key);
  }

  private static String renderField(Object value, Map<String, String> variables) {
    if (value == null) {
      return null;
    }
    return TemplateRenderer.render(String.valueOf(value), variables);
  }

  private static List<String> stringList(Object value, Map<String, String> variables) {
    if (value == null) {
      return List.of();
    }
    if (value instanceof List<?> list) {
      List<String> result = new ArrayList<>();
      for (Object item : list) {
        if (item != null && !String.valueOf(item).isBlank()) {
          result.add(TemplateRenderer.render(String.valueOf(item), variables));
        }
      }
      return result;
    }
    if (String.valueOf(value).isBlank()) {
      return List.of();
    }
    return List.of(TemplateRenderer.render(String.valueOf(value), variables));
  }

  private static Map<String, String> variables(Object value) {
    return stringMap(value, Map.of());
  }

  private static Map<String, String> stringMap(Object value, Map<String, String> variables) {
    if (value == null) {
      return Map.of();
    }

    Map<String, Object> object = optionalObject(value);
    Map<String, String> result = new LinkedHashMap<>();
    for (Map.Entry<String, Object> entry : object.entrySet()) {
      result.put(entry.getKey(), TemplateRenderer.render(String.valueOf(entry.getValue()), variables));
    }
    return result;
  }

  private static Map<String, Object> optionalObject(Object value) {
    if (value == null) {
      return Map.of();
    }
    return SimpleJson.asObject(value);
  }
}

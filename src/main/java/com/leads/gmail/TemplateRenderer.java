package com.leads.gmail;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TemplateRenderer {
  private static final Pattern VARIABLE = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_.-]+)\\s*}}");

  private TemplateRenderer() {}

  public static String render(String template, Map<String, String> variables) {
    if (template == null) {
      return null;
    }

    Matcher matcher = VARIABLE.matcher(template);
    StringBuilder rendered = new StringBuilder();

    while (matcher.find()) {
      String key = matcher.group(1);
      String replacement = variables.getOrDefault(key, matcher.group(0));
      matcher.appendReplacement(rendered, Matcher.quoteReplacement(replacement));
    }

    matcher.appendTail(rendered);
    return rendered.toString();
  }
}

package com.leads.gmail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class EnvLoader {
  private EnvLoader() {}

  public static Map<String, String> load(Path path) throws IOException {
    Map<String, String> values = new HashMap<>();

    if (!Files.exists(path)) {
      return values;
    }

    for (String line : Files.readAllLines(path)) {
      String trimmed = line.trim();

      if (trimmed.isEmpty() || trimmed.startsWith("#")) {
        continue;
      }

      int separator = trimmed.indexOf('=');
      if (separator < 1) {
        continue;
      }

      String key = trimmed.substring(0, separator).trim();
      String value = trimmed.substring(separator + 1).trim();
      values.put(key, unquote(value));
    }

    return values;
  }

  private static String unquote(String value) {
    if (value.length() >= 2) {
      char first = value.charAt(0);
      char last = value.charAt(value.length() - 1);
      if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
        return value.substring(1, value.length() - 1);
      }
    }

    return value;
  }
}

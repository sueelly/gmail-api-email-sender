package com.leads.gmail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SimpleJson {
  private SimpleJson() {}

  public static Object parse(String json) {
    return new Parser(json).parse();
  }

  @SuppressWarnings("unchecked")
  public static Map<String, Object> asObject(Object value) {
    if (value instanceof Map<?, ?> map) {
      return (Map<String, Object>) map;
    }
    throw new IllegalArgumentException("Expected JSON object.");
  }

  public static String quote(String value) {
    StringBuilder builder = new StringBuilder("\"");
    for (int index = 0; index < value.length(); index++) {
      char ch = value.charAt(index);
      switch (ch) {
        case '"' -> builder.append("\\\"");
        case '\\' -> builder.append("\\\\");
        case '\b' -> builder.append("\\b");
        case '\f' -> builder.append("\\f");
        case '\n' -> builder.append("\\n");
        case '\r' -> builder.append("\\r");
        case '\t' -> builder.append("\\t");
        default -> {
          if (ch < 0x20) {
            builder.append(String.format("\\u%04x", (int) ch));
          } else {
            builder.append(ch);
          }
        }
      }
    }
    return builder.append('"').toString();
  }

  private static final class Parser {
    private final String json;
    private int position;

    private Parser(String json) {
      this.json = json;
    }

    private Object parse() {
      Object value = parseValue();
      skipWhitespace();
      if (position != json.length()) {
        throw error("Unexpected trailing content");
      }
      return value;
    }

    private Object parseValue() {
      skipWhitespace();
      if (position >= json.length()) {
        throw error("Unexpected end of JSON");
      }

      char ch = json.charAt(position);
      return switch (ch) {
        case '{' -> parseObject();
        case '[' -> parseArray();
        case '"' -> parseString();
        case 't' -> parseLiteral("true", Boolean.TRUE);
        case 'f' -> parseLiteral("false", Boolean.FALSE);
        case 'n' -> parseLiteral("null", null);
        default -> {
          if (ch == '-' || Character.isDigit(ch)) {
            yield parseNumber();
          }
          throw error("Unexpected character: " + ch);
        }
      };
    }

    private Map<String, Object> parseObject() {
      expect('{');
      Map<String, Object> object = new LinkedHashMap<>();
      skipWhitespace();

      if (peek('}')) {
        position++;
        return object;
      }

      while (true) {
        skipWhitespace();
        String key = parseString();
        skipWhitespace();
        expect(':');
        object.put(key, parseValue());
        skipWhitespace();

        if (peek('}')) {
          position++;
          return object;
        }

        expect(',');
      }
    }

    private List<Object> parseArray() {
      expect('[');
      List<Object> array = new ArrayList<>();
      skipWhitespace();

      if (peek(']')) {
        position++;
        return array;
      }

      while (true) {
        array.add(parseValue());
        skipWhitespace();

        if (peek(']')) {
          position++;
          return array;
        }

        expect(',');
      }
    }

    private String parseString() {
      expect('"');
      StringBuilder builder = new StringBuilder();

      while (position < json.length()) {
        char ch = json.charAt(position++);
        if (ch == '"') {
          return builder.toString();
        }
        if (ch != '\\') {
          builder.append(ch);
          continue;
        }

        if (position >= json.length()) {
          throw error("Invalid escape sequence");
        }

        char escaped = json.charAt(position++);
        switch (escaped) {
          case '"' -> builder.append('"');
          case '\\' -> builder.append('\\');
          case '/' -> builder.append('/');
          case 'b' -> builder.append('\b');
          case 'f' -> builder.append('\f');
          case 'n' -> builder.append('\n');
          case 'r' -> builder.append('\r');
          case 't' -> builder.append('\t');
          case 'u' -> builder.append(parseUnicodeEscape());
          default -> throw error("Unsupported escape sequence: \\" + escaped);
        }
      }

      throw error("Unterminated string");
    }

    private char parseUnicodeEscape() {
      if (position + 4 > json.length()) {
        throw error("Invalid unicode escape");
      }

      String hex = json.substring(position, position + 4);
      position += 4;
      return (char) Integer.parseInt(hex, 16);
    }

    private Object parseNumber() {
      int start = position;
      if (peek('-')) {
        position++;
      }
      while (position < json.length() && Character.isDigit(json.charAt(position))) {
        position++;
      }
      if (peek('.')) {
        position++;
        while (position < json.length() && Character.isDigit(json.charAt(position))) {
          position++;
        }
      }
      if (position < json.length() && (json.charAt(position) == 'e' || json.charAt(position) == 'E')) {
        position++;
        if (position < json.length() && (json.charAt(position) == '+' || json.charAt(position) == '-')) {
          position++;
        }
        while (position < json.length() && Character.isDigit(json.charAt(position))) {
          position++;
        }
      }

      String number = json.substring(start, position);
      if (number.contains(".") || number.contains("e") || number.contains("E")) {
        return Double.parseDouble(number);
      }
      return Long.parseLong(number);
    }

    private Object parseLiteral(String literal, Object value) {
      if (!json.startsWith(literal, position)) {
        throw error("Expected " + literal);
      }
      position += literal.length();
      return value;
    }

    private void skipWhitespace() {
      while (position < json.length() && Character.isWhitespace(json.charAt(position))) {
        position++;
      }
    }

    private boolean peek(char expected) {
      return position < json.length() && json.charAt(position) == expected;
    }

    private void expect(char expected) {
      if (!peek(expected)) {
        throw error("Expected " + expected);
      }
      position++;
    }

    private IllegalArgumentException error(String message) {
      return new IllegalArgumentException(message + " at JSON position " + position);
    }
  }
}

package com.leads.gmail.cli;

import com.leads.gmail.EnvLoader;
import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

final class CliSupport {
  private CliSupport() {}

  static Map<String, String> loadEnv() throws IOException {
    Map<String, String> env = new HashMap<>(EnvLoader.load(Path.of(".env")));
    env.putAll(System.getenv());
    return env;
  }

  static boolean hasArg(String[] args, String expected) {
    for (String arg : args) {
      if (expected.equals(arg)) {
        return true;
      }
    }
    return false;
  }
}

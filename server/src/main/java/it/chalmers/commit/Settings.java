package it.chalmers.commit;

import it.chalmers.commit.controller.GammaClient;
import java.util.Optional;

/**
 * Settings read from environment variables, with defaults for local development. {@code gamma} is
 * empty unless both {@code GAMMA_CLIENT_ID} and {@code GAMMA_CLIENT_SECRET} are set.
 */
public record Settings(
    int port,
    String webOrigin,
    String dbUrl,
    String dbUser,
    String dbPassword,
    boolean devLogin,
    Optional<GammaClient.Config> gamma) {

  public static Settings fromEnvironment() {
    return new Settings(
        Integer.parseInt(env("PORT", "8080")),
        env("WEB_ORIGIN", "http://localhost:5173"),
        env("DB_URL", "jdbc:postgresql://localhost:5432/oop"),
        env("DB_USER", "postgres"),
        env("DB_PASSWORD", "postgres"),
        // Lets anyone log in as a dev user, so it is off unless explicitly turned on.
        env("DEV_LOGIN", "false").equalsIgnoreCase("true"),
        gammaFromEnvironment());
  }

  private static Optional<GammaClient.Config> gammaFromEnvironment() {
    String clientId = env("GAMMA_CLIENT_ID", "");
    String clientSecret = env("GAMMA_CLIENT_SECRET", "");
    if (clientId.isEmpty() || clientSecret.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(
        new GammaClient.Config(
            env("GAMMA_URL", "https://auth.chalmers.it"),
            clientId,
            clientSecret,
            env("GAMMA_REDIRECT_URI", "http://localhost:8080/api/login/gamma/callback"),
            Optional.of(env("GAMMA_API_KEY", "")).filter(key -> !key.isEmpty())));
  }

  private static String env(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }
}

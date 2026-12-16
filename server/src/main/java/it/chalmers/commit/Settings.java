package it.chalmers.commit;

import it.chalmers.commit.controller.GammaClient;
import it.chalmers.commit.notification.SmtpEmailSender;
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
    Optional<GammaClient.Config> gamma,
    Optional<SmtpEmailSender.Config> smtp) {

  public static Settings fromEnvironment() {
    return new Settings(
        Integer.parseInt(env("PORT", "8080")),
        env("WEB_ORIGIN", "http://localhost:5173"),
        env("DB_URL", "jdbc:postgresql://localhost:5432/oop"),
        env("DB_USER", "postgres"),
        env("DB_PASSWORD", "postgres"),
        // Lets anyone log in as a dev user, so it is off unless explicitly turned on.
        env("DEV_LOGIN", "false").equalsIgnoreCase("true"),
        gammaFromEnvironment(),
        smtpFromEnvironment());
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

  private static Optional<SmtpEmailSender.Config> smtpFromEnvironment() {
    String host = env("SMTP_HOST", "");
    if (host.isEmpty()) {
      return Optional.empty();
    }

    String from = env("SMTP_FROM", "");
    if (from.isEmpty()) {
      throw new IllegalArgumentException("SMTP_FROM is required when SMTP_HOST is set");
    }

    int port = Integer.parseInt(env("SMTP_PORT", "587"));
    if (port < 1 || port > 65535) {
      throw new IllegalArgumentException("SMTP_PORT must be between 1 and 65535");
    }

    String username = env("SMTP_USERNAME", "");
    String password = env("SMTP_PASSWORD", "");
    if (password.isEmpty()) {
      password = env("SMTP_APP_PASSWORD", "").replace(" ", "");
    }
    if (username.isEmpty() != password.isEmpty()) {
      throw new IllegalArgumentException("SMTP username and password must be supplied together");
    }

    String startTls = env("SMTP_STARTTLS", "true");
    if (!"true".equalsIgnoreCase(startTls) && !"false".equalsIgnoreCase(startTls)) {
      throw new IllegalArgumentException("SMTP_STARTTLS must be true or false");
    }

    return Optional.of(
        new SmtpEmailSender.Config(
            host, port, username, password, from, Boolean.parseBoolean(startTls)));
  }

  private static String env(String name, String fallback) {
    String value = System.getenv(name);
    return value == null || value.isBlank() ? fallback : value;
  }
}

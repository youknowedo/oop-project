package it.chalmers.commit.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

/**
 * Who is logged in, stored in the database so that logins survive a restart.
 *
 * <p>A session is identified by a random token that only the person who logged in is given. How
 * they proved who they are is not decided here, so every way of logging in uses {@link #start}.
 */
public class LoginSessions {

  /** How long a login lasts. Using it does not extend it. */
  public static final Duration LIFETIME = Duration.ofDays(7);

  private static final int TOKEN_BYTES = 32;

  private final Database database;
  private final SecureRandom random = new SecureRandom();

  public LoginSessions(Database database) {
    this.database = database;
  }

  /**
   * Starts a session for a stored user and returns its token. The token cannot be read back later.
   * Also removes sessions that have expired.
   */
  public String start(User user, Instant now) {
    byte[] bytes = new byte[TOKEN_BYTES];
    random.nextBytes(bytes);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

    database.inTransaction(
        session -> {
          session
              .createMutationQuery("delete from LoginSession s where s.expiresAt <= :now")
              .setParameter("now", now)
              .executeUpdate();
          User stored = session.getReference(User.class, user.getId());
          session.persist(new LoginSession(hash(token), stored, now.plus(LIFETIME)));
          return null;
        });
    return token;
  }

  /** The user logged in with the token, or empty if the token is unknown, ended or expired. */
  public Optional<User> findUser(String token, Instant now) {
    return database.inTransaction(
        session ->
            Optional.ofNullable(session.find(LoginSession.class, hash(token)))
                .filter(login -> login.isValidAt(now))
                .map(LoginSession::getUser));
  }

  /** Ends the session with the token, if there is one. */
  public void end(String token) {
    database.inTransaction(
        session ->
            session
                .createMutationQuery("delete from LoginSession s where s.tokenHash = :tokenHash")
                .setParameter("tokenHash", hash(token))
                .executeUpdate());
  }

  /** Ends every session of the users with these IDs. */
  public void endAllFor(List<String> userIds) {
    database.inTransaction(
        session ->
            session
                .createMutationQuery("delete from LoginSession s where s.user.id in :userIds")
                .setParameter("userIds", userIds)
                .executeUpdate());
  }

  private static String hash(String token) {
    try {
      MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(sha256.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError("Every Java runtime has SHA-256", e);
    }
  }
}

package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.model.LoginSessions;
import it.chalmers.commit.model.User;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Connects the login sessions to the browser, which keeps the session token in a cookie. Every way
 * of logging in calls {@link #logIn} once it knows who the user is.
 */
public class SessionCookies {

  private static final String NAME = "commit_session";

  /** A {@code Host} header that means the server is reached on the developer's own computer. */
  private static final Pattern LOCAL_HOST =
      Pattern.compile("(localhost|127\\.0\\.0\\.1|\\[::1])(:\\d+)?");

  private final LoginSessions sessions;

  public SessionCookies(LoginSessions sessions) {
    this.sessions = sessions;
  }

  /** The user the request is logged in as. */
  public Optional<User> user(Request request) {
    return request.cookie(NAME).flatMap(token -> sessions.findUser(token, Instant.now()));
  }

  /**
   * Starts a session for the user and returns the response with the cookie added. A session the
   * request already had is ended.
   */
  public Response logIn(Request request, User user, Response response) {
    end(request);
    String token = sessions.start(user, Instant.now());
    return response.withHeader("Set-Cookie", cookie(request, token, LoginSessions.LIFETIME));
  }

  /** Ends the request's session, if any, and returns the response that removes the cookie. */
  public Response logOut(Request request, Response response) {
    end(request);
    return response.withHeader("Set-Cookie", cookie(request, "", Duration.ZERO));
  }

  private void end(Request request) {
    request.cookie(NAME).ifPresent(sessions::end);
  }

  /**
   * {@code HttpOnly} hides the cookie from scripts, and {@code SameSite=Lax} keeps other sites from
   * sending it with their requests, while still allowing it when the user follows a link here, such
   * as back from a login page. The path is {@code /} so the web app's server gets it too.
   *
   * <p>Secure is left out only for local development over plain http, which some browsers would
   * otherwise refuse to store the cookie for. The server cannot see whether the proxy in front of
   * it was reached over https, but a deployed server is never addressed as localhost.
   */
  private static String cookie(Request request, String value, Duration maxAge) {
    String cookie =
        NAME + "=" + value + "; Path=/; Max-Age=" + maxAge.toSeconds() + "; HttpOnly; SameSite=Lax";
    return isLocal(request) ? cookie : cookie + "; Secure";
  }

  /**
   * Whether the server is reached on the developer's own computer, where cookies cannot be {@code
   * Secure} because it is served over plain http.
   */
  static boolean isLocal(Request request) {
    String host = request.header("Host");
    return host != null && LOCAL_HOST.matcher(host).matches();
  }
}

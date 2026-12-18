package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Authority;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.UserRole;
import it.chalmers.commit.model.Users;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Login with Gamma.
 *
 * <ol>
 *   <li>{@code GET /api/login/gamma} sends the browser to Gamma. A random {@code state} and PKCE
 *       verifier are kept in a short-lived cookie, so the callback can check that it continues a
 *       login this browser started.
 *   <li>Gamma sends the browser back to {@code GET /api/login/gamma/callback} with a code, which
 *       the server exchanges for the user's identity. The user is stored if new, gets their name
 *       and nick from Gamma, is logged in, and is sent on to the web app.
 * </ol>
 *
 * <p>Who is an admin or an organizer is decided in Gamma, by the user's authorities on our client
 * and their groups. Both are fetched on every login.
 */
public class GammaLoginController {

  private static final String COOKIE = "commit_gamma_login";
  private static final String COOKIE_PATH = "/api/login/gamma";
  private static final Duration COOKIE_LIFETIME = Duration.ofMinutes(10);
  private static final int RANDOM_BYTES = 32;

  private final GammaClient gamma;
  private final Users users;
  private final SessionCookies cookies;
  private final String webOrigin;
  private final SecureRandom random = new SecureRandom();

  public GammaLoginController(
      GammaClient gamma, Users users, SessionCookies cookies, String webOrigin) {
    this.gamma = gamma;
    this.users = users;
    this.cookies = cookies;
    this.webOrigin = webOrigin;
  }

  /** The page to come back to is kept with the state, since Gamma only returns the state. */
  public void register(Router router) {
    router.get(
        "/api/login/gamma",
        request -> {
          String state = randomToken();
          String verifier = randomToken();
          String next =
              Base64.getUrlEncoder()
                  .withoutPadding()
                  .encodeToString(
                      returnPath(request.queryParam("next").orElse(null))
                          .getBytes(StandardCharsets.UTF_8));
          return Response.redirect(gamma.authorizeUrl(state, challenge(verifier)))
              .withHeader(
                  "Set-Cookie",
                  loginCookie(request, state + "." + verifier + "." + next, COOKIE_LIFETIME));
        });

    router.get("/api/login/gamma/callback", this::callback);
  }

  /**
   * The picture is stored on every login, since its address changes when the picture does.
   *
   * <p>The name, nick and email are Gamma's to decide, so every login stores them again.
   *
   * <p>An error from Gamma, for example because the user pressed cancel there, fails the login.
   */
  private Response callback(Request request) throws InterruptedException {
    if (request.queryParam("error").isPresent()) {
      return failed(request);
    }
    String[] started =
        request
            .cookie(COOKIE)
            .map(value -> value.split("\\.", 3))
            .filter(parts -> parts.length == 3)
            .orElseThrow(
                () -> HttpException.badRequest("No Gamma login was started in this browser"));
    String state = request.queryParam("state").orElse("");
    if (!MessageDigest.isEqual(
        started[0].getBytes(StandardCharsets.UTF_8), state.getBytes(StandardCharsets.UTF_8))) {
      throw HttpException.badRequest("The Gamma login does not match the one this browser started");
    }
    String code =
        request
            .queryParam("code")
            .orElseThrow(() -> HttpException.badRequest("Gamma sent no code"));

    GammaClient.GammaUser gammaUser;
    try {
      gammaUser = gamma.fetchUser(code, started[1]);
    } catch (IOException e) {
      System.err.println("Gamma login failed: " + e.getMessage());
      return failed(request);
    }

    Optional<List<String>> groups = fetchGroups(gammaUser.id());
    Optional<Set<Authority>> authorities = fetchAuthorities(gammaUser.id());
    users.addIfMissing(
        new User(gammaUser.id(), gammaUser.name(), gammaUser.nick(), UserRole.STUDENT, List.of()));
    User user =
        users
            .update(
                gammaUser.id(),
                stored -> {
                  stored.updateName(gammaUser.name());
                  stored.updateNick(gammaUser.nick());
                  stored.updateCid(gammaUser.cid());
                  stored.updateEmail(gammaUser.email());
                  stored.updatePictureUrl(gammaUser.pictureUrl());
                  groups.ifPresent(stored::updateGroups);
                  authorities.ifPresent(stored::updateAuthorities);
                })
            .orElseThrow(() -> new IllegalStateException("The Gamma user was not stored"));
    String next = returnPath(decode(started[2]));
    Response response =
        Response.redirect(webOrigin + next)
            .withHeader("Set-Cookie", loginCookie(request, "", Duration.ZERO));
    return cookies.logIn(request, user, response);
  }

  /**
   * The groups to store for the user, or empty if Gamma could not say. The login still works then,
   * and the groups from last time are kept.
   */
  private Optional<List<String>> fetchGroups(String userId) throws InterruptedException {
    try {
      return Optional.of(GammaClient.organizerNames(gamma.fetchGroups(UUID.fromString(userId))));
    } catch (IOException | IllegalArgumentException e) {
      System.err.println("Gamma group lookup failed at login: " + e.getMessage());
      return Optional.empty();
    }
  }

  /**
   * The authorities to store for the user, or empty if Gamma could not say. The login still works
   * then, and the authorities from last time are kept.
   */
  private Optional<Set<Authority>> fetchAuthorities(String userId) throws InterruptedException {
    try {
      return gamma.fetchAuthorities(UUID.fromString(userId));
    } catch (IOException | RuntimeException e) {
      System.err.println("Gamma authority lookup failed at login: " + e.getMessage());
      return Optional.empty();
    }
  }

  /** The return path from the login cookie, or null if the browser sent something else. */
  private static String decode(String next) {
    try {
      return new String(Base64.getUrlDecoder().decode(next), StandardCharsets.UTF_8);
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /**
   * Only paths on this site are followed, so a crafted link cannot send someone elsewhere after
   * login. Anything else goes to the start page.
   */
  private static String returnPath(String next) {
    return next != null && next.matches("/(?![/\\\\])[\\w\\-./%?=&+~:,@!*'()#]*") ? next : "/";
  }

  /**
   * Back to the web app's login page, which tells the user the login did not work. The page to come
   * back to goes along, so that another try still ends up there.
   */
  private Response failed(Request request) {
    String next =
        request
            .cookie(COOKIE)
            .map(value -> value.split("\\.", 3))
            .filter(parts -> parts.length == 3)
            .map(parts -> returnPath(decode(parts[2])))
            .orElse("/");
    return Response.redirect(
            webOrigin
                + "/login?gamma=failed&next="
                + URLEncoder.encode(next, StandardCharsets.UTF_8))
        .withHeader("Set-Cookie", loginCookie(request, "", Duration.ZERO));
  }

  /**
   * {@code SameSite=Lax} still sends the cookie when Gamma redirects the browser back here, because
   * that is a top-level navigation.
   */
  private static String loginCookie(Request request, String value, Duration maxAge) {
    String cookie =
        COOKIE
            + "="
            + value
            + "; Path="
            + COOKIE_PATH
            + "; Max-Age="
            + maxAge.toSeconds()
            + "; HttpOnly; SameSite=Lax";
    return SessionCookies.isLocal(request) ? cookie : cookie + "; Secure";
  }

  private String randomToken() {
    byte[] bytes = new byte[RANDOM_BYTES];
    random.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  /** The PKCE S256 code challenge for the verifier (RFC 7636 section 4.2). */
  private static String challenge(String verifier) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new AssertionError("Every Java runtime has SHA-256", e);
    }
  }
}

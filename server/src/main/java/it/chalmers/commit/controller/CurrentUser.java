package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.model.User;
import java.util.Optional;

/** Finds out who is making a request, from its session cookie. */
public class CurrentUser {

  private final SessionCookies cookies;

  public CurrentUser(SessionCookies cookies) {
    this.cookies = cookies;
  }

  /** The user making the request, or answers 401 if they are not logged in. */
  public User of(Request request) {
    return ifLoggedIn(request).orElseThrow(() -> HttpException.unauthorized("Not logged in"));
  }

  /**
   * The user making the request, if they are logged in. For the routes that work without login: a
   * session that is unknown, ended or expired counts as not logged in.
   */
  public Optional<User> ifLoggedIn(Request request) {
    return cookies.user(request);
  }

  /** Answers 403 if the user is neither an organizer nor an admin. */
  static void requireOrganizer(User user) {
    if (!user.canOrganize()) {
      throw HttpException.forbidden("Only organizers can do this");
    }
  }

  /** Answers 403 if the user is not an admin. */
  static void requireAdmin(User user) {
    if (!user.isAdmin()) {
      throw HttpException.forbidden("Only admins can do this");
    }
  }
}

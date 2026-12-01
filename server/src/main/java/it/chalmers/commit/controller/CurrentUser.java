package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.model.User;

/** Finds out who is making a request, from its session cookie. */
public class CurrentUser {

  private final SessionCookies cookies;

  public CurrentUser(SessionCookies cookies) {
    this.cookies = cookies;
  }

  /** The user making the request, or answers 401 if they are not logged in. */
  public User of(Request request) {
    return cookies.user(request).orElseThrow(() -> HttpException.unauthorized("Not logged in"));
  }
}

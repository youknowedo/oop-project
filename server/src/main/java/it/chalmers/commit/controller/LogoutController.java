package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;

/** Ends a session, however it was started. */
public class LogoutController {

  private final SessionCookies cookies;

  public LogoutController(SessionCookies cookies) {
    this.cookies = cookies;
  }

  /**
   * Logging out works without a session too, so a browser holding an expired cookie can get rid of
   * it.
   */
  public void register(Router router) {
    router.post("/api/logout", request -> cookies.logOut(request, Response.noContent()));
  }
}

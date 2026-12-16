package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.view.EventView;
import java.time.LocalDateTime;

/**
 * What only admins can see. Changing an event goes through {@link EventController}, which lets
 * admins manage every event.
 */
public class AdminController {

  private final CurrentUser currentUser;
  private final Events events;

  public AdminController(CurrentUser currentUser, Events events) {
    this.currentUser = currentUser;
    this.events = events;
  }

  public void register(Router router) {
    router.get(
        "/api/admin/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireAdmin(user);
          EventSearch search = EventController.eventSearch(request);
          EventPage page = EventController.eventPage(request);
          LocalDateTime now = LocalDateTime.now();
          return Response.ok(
              events.searchAll(search, page, now).stream()
                  .map(event -> EventView.of(event, now))
                  .toList());
        });
  }
}

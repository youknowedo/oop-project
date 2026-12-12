package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.OrganizerView;
import it.chalmers.commit.view.UserView;
import java.util.ArrayList;
import java.util.List;

/** The current user's own information, events and registrations. */
public class UserController {

  /** The body of {@code PUT /api/me}. A field that is left out is not changed. */
  record UpdateMe(List<String> foodPreferences) {}

  private final CurrentUser currentUser;
  private final Users users;
  private final Events events;

  public UserController(CurrentUser currentUser, Users users, Events events) {
    this.currentUser = currentUser;
    this.users = users;
    this.events = events;
  }

  public void register(Router router) {
    router.get("/api/me", request -> Response.ok(UserView.of(currentUser.of(request))));

    router.put(
        "/api/me",
        request -> {
          User user = currentUser.of(request);
          UpdateMe update = request.body(UpdateMe.class);
          User saved =
              users
                  .update(user.getId(), stored -> apply(update, stored))
                  .orElseThrow(() -> HttpException.unauthorized("Unknown user"));
          return Response.ok(UserView.of(saved));
        });

    // For picking who to add to an event, so it only names users who can be added.
    router.get(
        "/api/organizers",
        request -> {
          CurrentUser.requireOrganizer(currentUser.of(request));
          String text = request.queryParam("q").orElse("");
          return Response.ok(
              users.searchOrganizers(text, 10).stream().map(OrganizerView::of).toList());
        });

    router.get(
        "/api/me/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireOrganizer(user);
          EventSearch search = EventController.eventSearch(request);
          EventPage page = EventController.eventPage(request);
          return Response.ok(
              events.searchOwnedBy(user, search, page).stream().map(EventView::of).toList());
        });

    router.get(
        "/api/me/signups",
        request -> {
          User user = currentUser.of(request);
          return Response.ok(
              events.all().stream()
                  .flatMap(event -> MyRegistrationView.of(event, user).stream())
                  .toList());
        });
  }

  private static void apply(UpdateMe update, User user) {
    if (update.foodPreferences() != null) {
      for (String preference : new ArrayList<>(user.getFoodPreferences())) {
        user.removeFoodPreference(preference);
      }
      update.foodPreferences().forEach(user::addFoodPreference);
    }
  }
}

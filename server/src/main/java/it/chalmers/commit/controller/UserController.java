package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.notification.NotificationType;
import it.chalmers.commit.persistence.NotificationSubscriptions;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.UserView;
import java.util.ArrayList;
import java.util.List;

/** The current user's own information, events and registrations. */
public class UserController {

  /** The body of {@code PUT /api/me}. A field that is left out is not changed. */
  record UpdateMe(String name, List<String> foodPreferences) {}

  private final CurrentUser currentUser;
  private final Users users;
  private final Events events;
  private final NotificationSubscriptions subscriptions;

  public UserController(
      CurrentUser currentUser,
      Users users,
      Events events,
      NotificationSubscriptions subscriptions) {
    this.currentUser = currentUser;
    this.users = users;
    this.events = events;
    this.subscriptions = subscriptions;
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

    router.get(
        "/api/me/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireOrganizer(user);
          List<EventView> organized = new ArrayList<>();
          for (Event event : events.all()) {
            synchronized (event) {
              if (event.isOrganizedBy(user)) {
                organized.add(EventView.of(event));
              }
            }
          }
          return Response.ok(organized);
        });

    router.get(
        "/api/me/signups",
        request -> {
          User user = currentUser.of(request);
          List<MyRegistrationView> registrations = new ArrayList<>();
          for (Event event : events.all()) {
            synchronized (event) {
              MyRegistrationView.of(event, user).ifPresent(registrations::add);
            }
          }
          return Response.ok(registrations);
        });

    router.get(
        "/api/me/notification-preferences",
        request -> {
          String userId = currentUser.of(request).getId();
          boolean enabled = subscriptions.isSubscribed(userId, NotificationType.NEW_TICKETS);
          return Response.ok(new NotificationPreferences(enabled));
        });

    router.put(
        "/api/me/notification-preferences",
        request -> {
          String userId = currentUser.of(request).getId();
          var update = request.body(UpdateNotificationPreferences.class);
          if (update == null || update.newTickets() == null) {
            throw HttpException.badRequest("newTickets is required");
          }

          subscriptions.setSubscribed(userId, NotificationType.NEW_TICKETS, update.newTickets());
          return Response.ok(new NotificationPreferences(update.newTickets()));
        });
  }

  private static void apply(UpdateMe update, User user) {
    if (update.name() != null) {
      user.updateName(update.name());
    }
    if (update.foodPreferences() != null) {
      for (String preference : new ArrayList<>(user.getFoodPreferences())) {
        user.removeFoodPreference(preference);
      }
      update.foodPreferences().forEach(user::addFoodPreference);
    }
  }

  record NotificationPreferences(boolean newTickets) {}

  record UpdateNotificationPreferences(Boolean newTickets) {}
}

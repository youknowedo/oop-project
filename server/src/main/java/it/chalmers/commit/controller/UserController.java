package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.NotificationSubscriptions;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyDataView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.OrganizerView;
import it.chalmers.commit.view.UserView;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** The current user's own information, events and registrations. */
public class UserController {

  /** The body of {@code PUT /api/me}. A field that is left out is not changed. */
  record UpdateMe(
      List<String> foodPreferences, Boolean foodConsent, Boolean showInParticipantLists) {}

  private final CurrentUser currentUser;
  private final SessionCookies cookies;
  private final Users users;
  private final Events events;
  private final NotificationSubscriptions subscriptions;

  public UserController(
      CurrentUser currentUser,
      SessionCookies cookies,
      Users users,
      Events events,
      NotificationSubscriptions subscriptions) {
    this.currentUser = currentUser;
    this.cookies = cookies;
    this.users = users;
    this.events = events;
    this.subscriptions = subscriptions;
  }

  /**
   * {@code GET /api/organizers} is for picking who to add to an event, so it only names users who
   * can be added.
   *
   * <p>Deleting the user ends the login, and also removes the browser's cookie.
   *
   * <p>The routes about consent and the user's own data work before consent has been given, since
   * they are how the user gets to know what is stored and to accept or refuse.
   */
  public void register(Router router) {
    router.get("/api/me", request -> Response.ok(UserView.of(currentUser.ofUnconsented(request))));

    router.post(
        "/api/me/consent",
        request -> {
          User user = currentUser.ofUnconsented(request);
          User saved =
              users
                  .update(user.getId(), stored -> stored.acceptNotice(Instant.now()))
                  .orElseThrow(() -> HttpException.unauthorized("Unknown user"));
          return Response.ok(UserView.of(saved));
        });

    router.get(
        "/api/me/data",
        request -> {
          User user = currentUser.ofUnconsented(request);
          return Response.ok(MyDataView.of(user, events.withRegistrationOrOrganizer(user)));
        });

    router.delete(
        "/api/me",
        request -> {
          User user = currentUser.ofUnconsented(request);
          users.delete(user.getId());
          return cookies.logOut(request, Response.noContent());
        });

    router.put(
        "/api/me",
        request -> {
          User user = currentUser.of(request);
          UpdateMe update = request.body(UpdateMe.class);
          if (update.foodPreferences() != null
              && update.foodPreferences().stream().anyMatch(preference -> preference == null)) {
            throw HttpException.badRequest("A food preference cannot be null");
          }
          User saved =
              users
                  .update(user.getId(), stored -> apply(update, stored))
                  .orElseThrow(() -> HttpException.unauthorized("Unknown user"));
          return Response.ok(UserView.of(saved));
        });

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
          EventSearch search = EventQuery.eventSearch(request);
          EventPage page = EventQuery.eventPage(request);
          LocalDateTime now = LocalDateTime.now();
          return Response.ok(
              events.searchOwnedBy(user, search, page, now).stream()
                  .map(event -> EventView.of(event, now))
                  .toList());
        });

    router.get(
        "/api/me/signups",
        request -> {
          User user = currentUser.of(request);
          LocalDateTime now = LocalDateTime.now();
          return Response.ok(
              events.withRegistrationOf(user).stream()
                  .flatMap(event -> MyRegistrationView.of(event, user, now).stream())
                  .toList());
        });

    router.get(
        "/api/events/{id}/signup-reminder",
        request -> {
          User user = currentUser.of(request);
          var event = new EventAccess(events).find(request, user);
          boolean enabled = subscriptions.isSubscribed(user.getId(), event.getId());
          return Response.ok(new SignupReminder(enabled));
        });

    router.put(
        "/api/events/{id}/signup-reminder",
        request -> {
          User user = currentUser.of(request);
          var event = new EventAccess(events).find(request, user);
          var update = request.body(UpdateSignupReminder.class);
          if (update == null || update.enabled() == null) {
            throw HttpException.badRequest("enabled is required");
          }

          if (!subscriptions.updateSubscription(user.getId(), event.getId(), update.enabled())) {
            throw HttpException.badRequest("Signup reminders are unavailable for this event");
          }
          return Response.ok(new SignupReminder(update.enabled()));
        });
  }

  /**
   * The consent comes first, so preferences can be saved in the same request that agrees to it.
   * Withdrawing it removes the preferences, and sending some together with it is refused.
   */
  private static void apply(UpdateMe update, User user) {
    if (update.showInParticipantLists() != null) {
      user.showInParticipantLists(update.showInParticipantLists());
    }
    if (update.foodConsent() != null) {
      if (update.foodConsent()) {
        user.giveFoodConsent(Instant.now());
      } else {
        user.withdrawFoodConsent();
      }
    }
    if (update.foodPreferences() != null) {
      for (String preference : new ArrayList<>(user.getFoodPreferences())) {
        user.removeFoodPreference(preference);
      }
      update.foodPreferences().forEach(user::addFoodPreference);
    }
  }

  record SignupReminder(boolean enabled) {}

  record UpdateSignupReminder(Boolean enabled) {}
}

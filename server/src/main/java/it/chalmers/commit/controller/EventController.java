package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventStatus;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.RegistrationStatus;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.notification.Notification;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.NotificationType;
import it.chalmers.commit.persistence.NotificationSubscriptions;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.RegistrationsView;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * The event endpoints, including signing up. The rules (capacity, queue, deadlines) live in {@link
 * Event}, so the handlers only check who is allowed, call the model and answer with a view.
 *
 * <p>An {@link Event} is not safe to use from several threads, and the server handles requests in
 * parallel, so every handler works on an event inside {@code synchronized (event)}.
 */
public class EventController {

  /** The body of {@code POST /api/events} and {@code PUT /api/events/{id}}. */
  record EventBody(
      String name,
      String description,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {}

  private final CurrentUser currentUser;
  private final Users users;
  private final Events events;

  private final NotificationSubscriptions subscriptions;
  private final NotificationSystem notifications;

  public EventController(
      CurrentUser currentUser,
      Users users,
      Events events,
      NotificationSubscriptions subscriptions,
      NotificationSystem notifications) {
    this.currentUser = currentUser;
    this.users = users;
    this.events = events;
    this.subscriptions = subscriptions;
    this.notifications = notifications;
  }

  public void register(Router router) {
    router.get(
        "/api/events",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          return Response.ok(
              events.all().stream()
                  .filter(event -> isVisible(event, viewer))
                  .map(this::view)
                  .toList());
        });

    router.post(
        "/api/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireOrganizer(user);
          EventBody body = request.body(EventBody.class);
          Event event =
              new Event(
                  UUID.randomUUID().toString(),
                  user,
                  body.name(),
                  body.description(),
                  body.date(),
                  body.endDate(),
                  body.capacity(),
                  body.signupDeadline());
          events.add(event);
          return Response.created(view(event));
        });

    router.get(
        "/api/events/{id}",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          return Response.ok(view(find(request, viewer)));
        });

    router.put(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          EventBody body = request.body(EventBody.class);

          String eventName;
          List<String> admittedUserIds;
          Response response;

          synchronized (event) {
            requireOrganizerOf(event, user);
            admittedUserIds =
                event.updateEvent(
                    body.name(),
                    body.description(),
                    body.date(),
                    body.endDate(),
                    body.capacity(),
                    body.signupDeadline());
            response = Response.ok(EventView.of(event));
            eventName = event.getName();
          }

          for (String admittedUserId : admittedUserIds) {
            notifyAdmitted(eventName, admittedUserId);
          }
          return response;
        });

    // Creating and publishing are separate steps, so an event starts out as a
    // private draft.
    router.post(
        "/api/events/{id}/publish",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);

          boolean canSignup;
          String eventName;
          Response response;
          synchronized (event) {
            requireOrganizerOf(event, user);
            event.publishEvent();
            canSignup = event.canSignup();
            eventName = event.getName();
            response = Response.ok(EventView.of(event));
          }

          if (canSignup) {
            announceNewTickets(eventName);
          }
          return response;
        });

    router.delete(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);

          String eventName;
          List<String> attendeesIds = new ArrayList<>();
          Response response;
          synchronized (event) {
            requireOrganizerOf(event, user);
            eventName = event.getName();
            if (event.getStatus() == EventStatus.DRAFT) {
              events.remove(event);
              return Response.ok(java.util.Map.of("deleted", true));
            }
            for (Registration attendee : event.getAttendees()) {
              attendeesIds.add(attendee.getUser().getId());
            }
            for (Registration queuedAttendee : event.getQueue()) {
              attendeesIds.add(queuedAttendee.getUser().getId());
            }
            event.cancelEvent();
            response = Response.ok(EventView.of(event));
          }

          for (String userId : attendeesIds) {
            notifications.notifyObserver(
                new Notification(
                    NotificationType.EVENT_CANCELLED,
                    userId,
                    eventName + " är inställt",
                    "Eventet " + eventName + " har ställts in."));
          }

          return response;
        });

    router.post(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);

          String eventName;
          String admittedUserId = null;
          Response response;

          synchronized (event) {
            Registration registration = event.signUp(user);
            if (registration.getStatus() == RegistrationStatus.ATTENDING) {
              admittedUserId = registration.getUser().getId();
            }

            eventName = event.getName();
            response = Response.created(MyRegistrationView.of(event, user).orElseThrow());
          }

          if (admittedUserId != null) {
            notifyAdmitted(eventName, admittedUserId);
          }
          return response;
        });

    router.delete(
        "/api/events/{id}/signups/me",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);

          String eventName;
          List<String> admittedUserIds;
          Response response;

          synchronized (event) {
            admittedUserIds = event.cancelSignup(user);
            eventName = event.getName();
            response = Response.ok(EventView.of(event));
          }

          notifications.notifyObserver(
              new Notification(
                  NotificationType.SIGNUP_CANCELLED,
                  user.getId(),
                  "Din anmälan har avbokats",
                  "Din anmälan till " + eventName + " har avbokats."));

          for (String admittedUserId : admittedUserIds) {
            notifyAdmitted(eventName, admittedUserId);
          }
          return response;
        });

    router.get(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          synchronized (event) {
            requireOrganizerOf(event, user);
            return Response.ok(RegistrationsView.of(event, users));
          }
        });
  }

  private EventView view(Event event) {
    synchronized (event) {
      return EventView.of(event);
    }
  }

  /**
   * The event in the path, if the viewer may see it. A hidden draft answers 404 just like an ID
   * that does not exist, so nobody can tell that it is there.
   */
  private Event find(Request request, User viewer) {
    return events
        .find(request.pathParam("id"))
        .filter(event -> isVisible(event, viewer))
        .orElseThrow(() -> HttpException.notFound("Event not found"));
  }

  private boolean isVisible(Event event, User viewer) {
    synchronized (event) {
      return event.isVisibleTo(viewer);
    }
  }

  private static void requireOrganizerOf(Event event, User user) {
    CurrentUser.requireOrganizer(user);
    if (!event.isOrganizedBy(user)) {
      throw HttpException.forbidden("Only the event's organizer can do this");
    }
  }

  private void announceNewTickets(String eventName) {
    NotificationType type = NotificationType.NEW_TICKETS;

    for (String userId : subscriptions.findSubscriberIds(type)) {
      notifications.notifyObserver(
          new Notification(
              type,
              userId,
              "Öppen anmälan för " + eventName,
              "Nu kan du anmäla dig till " + eventName + "!"));
    }
  }

  private void notifyAdmitted(String eventName, String userId) {
    notifications.notifyObserver(
        new Notification(
            NotificationType.EVENT_ADMITTED,
            userId,
            "You're in!",
            "Your spot at " + eventName + " is confirmed."));
  }
}

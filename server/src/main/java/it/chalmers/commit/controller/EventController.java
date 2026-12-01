package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventCategory;
import it.chalmers.commit.model.EventInfo;
import it.chalmers.commit.model.EventStatus;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.RegistrationsView;
import java.time.LocalDateTime;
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
      String summary,
      EventCategory category,
      String location,
      String organizer,
      int price,
      String dressCode,
      boolean includesFood,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {

    EventInfo info() {
      return new EventInfo(summary, category, location, organizer, price, dressCode, includesFood);
    }
  }

  private final CurrentUser currentUser;
  private final Users users;
  private final Events events;

  public EventController(CurrentUser currentUser, Users users, Events events) {
    this.currentUser = currentUser;
    this.users = users;
    this.events = events;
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
                  body.info(),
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
          synchronized (event) {
            requireOrganizerOf(event, user);
            event.updateEvent(
                body.name(),
                body.description(),
                body.info(),
                body.date(),
                body.endDate(),
                body.capacity(),
                body.signupDeadline());
            return Response.ok(EventView.of(event));
          }
        });

    // Creating and publishing are separate steps, so an event starts out as a private draft.
    router.post(
        "/api/events/{id}/publish",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          synchronized (event) {
            requireOrganizerOf(event, user);
            event.publishEvent();
            return Response.ok(EventView.of(event));
          }
        });

    router.delete(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          synchronized (event) {
            requireOrganizerOf(event, user);
            if (event.getStatus() == EventStatus.DRAFT) {
              events.remove(event);
              return Response.ok(java.util.Map.of("deleted", true));
            }
            event.cancelEvent();
            return Response.ok(EventView.of(event));
          }
        });

    router.post(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          synchronized (event) {
            event.signUp(user);
            return Response.created(MyRegistrationView.of(event, user).orElseThrow());
          }
        });

    router.delete(
        "/api/events/{id}/signups/me",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          synchronized (event) {
            event.cancelSignup(user);
            return Response.ok(EventView.of(event));
          }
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
}

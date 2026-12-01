package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventCategory;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.EventStatus;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.RegistrationsView;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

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
      LocalDateTime signupDeadline,
      String category) {
    EventCategory categoryOr(EventCategory fallback) {
      if (category == null) {
        return fallback;
      }
      return category.isBlank() ? null : EventCategory.fromValue(category);
    }
  }

  record SearchEntry(String id, String startsAt, String category, List<String> textFields) {
    SearchEntry {
      Objects.requireNonNull(id, "Event ID is required");
      Objects.requireNonNull(startsAt, "Event start time is required");
      Objects.requireNonNull(textFields, "Event text fields are required");
    }

    Instant startTime() {
      try {
        return Instant.parse(startsAt);
      } catch (DateTimeParseException e) {
        throw HttpException.badRequest("Invalid event start time");
      }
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
          EventSearch search = eventSearch(request);
          return Response.ok(
              events.all().stream()
                  .flatMap(
                      event -> {
                        synchronized (event) {
                          return event.isVisibleTo(viewer) && search.matches(event)
                              ? Stream.of(EventView.of(event))
                              : Stream.empty();
                        }
                      })
                  .toList());
        });

    // The prototype supplies its own visible events until it uses this server as its event store.
    router.post(
        "/api/events/search",
        request -> {
          EventSearch search = eventSearch(request);
          SearchEntry[] entries = request.body(SearchEntry[].class);
          return Response.ok(
              Stream.of(entries)
                  .filter(
                      entry ->
                          search.matches(entry.startTime(), entry.category(), entry.textFields()))
                  .map(SearchEntry::id)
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
                  body.signupDeadline(),
                  body.categoryOr(null));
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
                body.date(),
                body.endDate(),
                body.capacity(),
                body.signupDeadline(),
                body.categoryOr(event.getCategory()));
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

  private static EventSearch eventSearch(Request request) {
    return new EventSearch(
        request.queryParam("q"),
        request.queryParam("category"),
        request.queryParam("from"),
        request.queryParam("to"));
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

package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import java.util.function.Consumer;

/**
 * Finds and changes the event in the path for the event controllers, and holds the checks of who
 * may see or manage it.
 */
final class EventAccess {

  private final Events events;

  EventAccess(Events events) {
    this.events = events;
  }

  /** Changes the event in the path and saves it, if the user may see it. */
  Event change(Request request, User user, Consumer<Event> change) {
    return events
        .update(
            request.pathParam("id"),
            event -> {
              requireVisible(event, user);
              change.accept(event);
            })
        .orElseThrow(EventAccess::eventNotFound);
  }

  /** The event in the path, if the viewer may see it. */
  Event find(Request request, User viewer) {
    Event event = events.find(request.pathParam("id")).orElseThrow(EventAccess::eventNotFound);
    requireVisible(event, viewer);
    return event;
  }

  /**
   * A hidden draft answers 404 just like an ID that does not exist, so nobody can tell that it is
   * there.
   */
  static void requireVisible(Event event, User viewer) {
    if (!event.isVisibleTo(viewer)) {
      throw eventNotFound();
    }
  }

  static HttpException eventNotFound() {
    return HttpException.notFound("Event not found");
  }

  static void requireManagerOf(Event event, User user) {
    if (!event.isManagedBy(user)) {
      throw HttpException.forbidden("Only the event's organizer or an admin can do this");
    }
  }
}

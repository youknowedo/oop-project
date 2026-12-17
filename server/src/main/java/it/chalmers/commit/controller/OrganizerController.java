package it.chalmers.commit.controller;

import static it.chalmers.commit.controller.EventAccess.requireManagerOf;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.OrganizerView;
import java.util.List;

/** The endpoints for who organizes an event. */
public class OrganizerController {

  private final CurrentUser currentUser;
  private final Users users;
  private final EventAccess access;

  public OrganizerController(CurrentUser currentUser, Events events, Users users) {
    this.currentUser = currentUser;
    this.users = users;
    this.access = new EventAccess(events);
  }

  /** Whoever manages the event can give another organizer the same access. */
  public void register(Router router) {
    router.get(
        "/api/events/{id}/organizers",
        request -> {
          User user = currentUser.of(request);
          Event event = access.find(request, user);
          requireManagerOf(event, user);
          return Response.ok(viewOf(event));
        });

    router.put(
        "/api/events/{id}/organizers/{userId}",
        request -> {
          User user = currentUser.of(request);
          User organizer = organizerToChange(request, user);
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.addOrganizer(organizer);
                  });
          return Response.ok(viewOf(event));
        });

    router.delete(
        "/api/events/{id}/organizers/{userId}",
        request -> {
          User user = currentUser.of(request);
          User organizer = organizerToChange(request, user);
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.removeOrganizer(organizer);
                  });
          return Response.ok(viewOf(event));
        });
  }

  private List<OrganizerView> viewOf(Event event) {
    return OrganizerView.allOf(event, users.inGroup(event.getInfo().organizer()));
  }

  /**
   * The user in the path. The caller must manage the event first, so nobody else can find out which
   * IDs belong to users.
   */
  private User organizerToChange(Request request, User caller) {
    requireManagerOf(access.find(request, caller), caller);
    return users
        .find(request.pathParam("userId"))
        .orElseThrow(() -> HttpException.notFound("User not found"));
  }
}

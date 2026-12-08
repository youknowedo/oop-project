package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.Users;
import java.util.List;

/** Everyone registered for an event: the attendees and the queue in the order of admission. */
public record RegistrationsView(List<RegistrationView> attendees, List<RegistrationView> queue) {

  /** Names come from the stored users, since the ones held by the event may be out of date. */
  public static RegistrationsView of(Event event, Users users) {
    return new RegistrationsView(
        views(event.getAttendees(), users), views(event.getQueue(), users));
  }

  private static List<RegistrationView> views(List<Registration> registrations, Users users) {
    return registrations.stream()
        .map(
            registration ->
                users.find(registration.getUser().getId()).orElse(registration.getUser()))
        .map(RegistrationView::of)
        .toList();
  }
}

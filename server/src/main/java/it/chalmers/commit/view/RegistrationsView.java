package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import java.util.List;

/** Everyone registered for an event: the attendees and the queue in the order of admission. */
public record RegistrationsView(List<RegistrationView> attendees, List<RegistrationView> queue) {

  public static RegistrationsView of(Event event) {
    return new RegistrationsView(views(event.getAttendees()), views(event.getQueue()));
  }

  private static List<RegistrationView> views(List<Registration> registrations) {
    return registrations.stream()
        .map(registration -> RegistrationView.of(registration.getUser()))
        .toList();
  }
}

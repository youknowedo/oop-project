package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import java.util.List;

/** Everyone registered for an event: the attendees and the queue in the order of admission. */
public record RegistrationsView(List<RegistrationView> attendees, List<RegistrationView> queue) {

  public static RegistrationsView of(Event event) {
    return new RegistrationsView(
        event.getAttendees().stream().map(RegistrationView::of).toList(),
        event.getQueue().stream().map(RegistrationView::of).toList());
  }
}

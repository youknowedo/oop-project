package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import java.util.List;

/**
 * Everyone registered for an event: the attendees and the queue in the order of admission, the
 * attendees who were marked as no-shows, and the questions the answers in each registration belong
 * to.
 */
public record RegistrationsView(
    List<RegistrationView> attendees,
    List<RegistrationView> noShows,
    List<RegistrationView> queue,
    List<QuestionView> questions) {

  public static RegistrationsView of(Event event) {
    return new RegistrationsView(
        views(event, event.getAttendees()),
        views(event, event.getNoShows()),
        views(event, event.getQueue()),
        event.getQuestions().stream().map(QuestionView::of).toList());
  }

  private static List<RegistrationView> views(Event event, List<Registration> registrations) {
    return registrations.stream()
        .map(registration -> RegistrationView.of(event, registration))
        .toList();
  }
}

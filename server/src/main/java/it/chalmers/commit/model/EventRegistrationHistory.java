package it.chalmers.commit.persistence;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.RegistrationHistory;
import it.chalmers.commit.model.User;
import java.util.List;
import java.util.Objects;

/** Reads registration outcomes across events for the weighted queue. */
public class EventRegistrationHistory implements RegistrationHistory {

  private final Events events;

  public EventRegistrationHistory(Events events) {
    this.events = Objects.requireNonNull(events, "Events are required");
  }

  @Override
  public List<Outcome> pastRegistrationsOf(User user) {
    Objects.requireNonNull(user, "User is required");
    return events.all().stream()
        .flatMap(
            event ->
                event.getRegistrations().stream()
                    .filter(registration -> registration.getUser().equals(user))
                    .map(registration -> outcome(event, registration)))
        .toList();
  }

  private static Outcome outcome(Event event, Registration registration) {
    return new RegistrationHistory.Outcome(
        registration.getStatus(), event.getDate(), registration.getCancelledAt());
  }
}

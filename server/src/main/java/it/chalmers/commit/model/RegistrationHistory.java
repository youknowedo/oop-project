package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.List;

/** Supplies the completed registration outcomes used to calculate queue weights. */
public interface RegistrationHistory {

  /** Outcomes for this user, including the event date needed to identify late cancellations. */
  List<Outcome> pastRegistrationsOf(User user);

  record Outcome(
      RegistrationStatus status, LocalDateTime eventDate, LocalDateTime cancelledAt) {}
}

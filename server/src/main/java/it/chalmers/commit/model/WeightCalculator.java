package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Calculates a user's queue penalty from their previous registrations. */
public class WeightCalculator {

  // Policy values; change these if the team chooses different penalties.
  private static final int NO_SHOW_WEIGHT = 3;
  private static final int LATE_CANCEL_WEIGHT = 1;
  private static final int MAX_WEIGHT = 6;
  private static final int HISTORY_MONTHS = 12;
  private static final int LATE_CANCEL_HOURS = 24;

  private final RegistrationHistory history;

  public WeightCalculator(RegistrationHistory history) {
    this.history = Objects.requireNonNull(history, "Registration history is required");
  }

  /** Returns the user's capped penalty: no-shows * 3 + late cancellations * 1. */
  public int weightOf(User user) {
    Objects.requireNonNull(user, "User is required");
    List<RegistrationHistory.Outcome> registrations =
        Objects.requireNonNull(
            history.pastRegistrationsOf(user), "Past registrations are required");

    LocalDateTime now = LocalDateTime.now();
    LocalDateTime since = now.minusMonths(HISTORY_MONTHS);
    int noShows = 0;
    int lateCancels = 0;

    for (RegistrationHistory.Outcome registration : registrations) {
      if (registration.status() == RegistrationStatus.NO_SHOW
          && !registration.eventDate().isBefore(since)
          && !registration.eventDate().isAfter(now)) {
        noShows++;
      } else if (registration.status() == RegistrationStatus.CANCELLED
          && registration.cancelledAt() != null
          && !registration.cancelledAt().isBefore(since)
          && registration
              .cancelledAt()
              .isAfter(registration.eventDate().minusHours(LATE_CANCEL_HOURS))
          && registration.cancelledAt().isBefore(registration.eventDate())) {
        lateCancels++;
      }
    }

    long weight = (long) noShows * NO_SHOW_WEIGHT + (long) lateCancels * LATE_CANCEL_WEIGHT;
    return (int) Math.min(MAX_WEIGHT, weight);
  }
}

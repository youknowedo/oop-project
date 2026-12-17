package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/** Calculates a user's queue penalty from their previous registrations. */
public class WeightCalculator {

  private final RegistrationHistory history;

  private final Supplier<LocalDateTime> clock;

  /** The clock is asked for the current time each time a weight is calculated. */
  public WeightCalculator(RegistrationHistory history, Supplier<LocalDateTime> clock) {
    this.history = Objects.requireNonNull(history, "Registration history is required");
    this.clock = Objects.requireNonNull(clock, "Clock is required");
  }

  /**
   * Returns the number of no-shows in a row, counting back from the user's latest finished event.
   * Attending an event resets the count to 0. Cancelling, even late, neither adds to nor ends the
   * streak, since it gives someone else the spot.
   */
  public int weightOf(User user) {
    Objects.requireNonNull(user, "User is required");
    List<RegistrationHistory.Outcome> registrations =
        Objects.requireNonNull(
            history.pastRegistrationsOf(user), "Past registrations are required");

    LocalDateTime now = clock.get();
    int streak = 0;

    for (RegistrationHistory.Outcome registration :
        registrations.stream()
            .filter(r -> !r.eventDate().isAfter(now))
            .sorted(Comparator.comparing(RegistrationHistory.Outcome::eventDate).reversed())
            .toList()) {
      if (registration.status() == RegistrationStatus.NO_SHOW) {
        streak++;
      } else if (registration.status() == RegistrationStatus.ATTENDING) {
        break;
      }
    }

    return streak;
  }
}

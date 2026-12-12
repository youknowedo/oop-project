package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Everyone registered for an event: the attendees and the queue in the order of admission, how many
 * of the attendees have each food preference, and the questions the answers in each registration
 * belong to.
 */
public record RegistrationsView(
    List<RegistrationView> attendees,
    List<RegistrationView> queue,
    List<FoodPreferenceCount> foodPreferenceCounts,
    List<QuestionView> questions) {

  /** How many attendees have one food preference. */
  public record FoodPreferenceCount(String foodPreference, int count) {}

  public static RegistrationsView of(Event event) {
    List<RegistrationView> attendees = views(event, event.getAttendees());
    return new RegistrationsView(
        attendees,
        views(event, event.getQueue()),
        counts(attendees),
        event.getQuestions().stream().map(QuestionView::of).toList());
  }

  private static List<RegistrationView> views(Event event, List<Registration> registrations) {
    return registrations.stream()
        .map(registration -> RegistrationView.of(event, registration))
        .toList();
  }

  // Only the attendees count, since the queue does not get food. Preferences are trimmed and
  // lowercased first, so "Vegan " and "vegan" are counted as the same one. Sorted by the text.
  private static List<FoodPreferenceCount> counts(List<RegistrationView> attendees) {
    Map<String, Integer> totals = new TreeMap<>();
    for (RegistrationView attendee : attendees) {
      for (String preference : attendee.foodPreferences()) {
        String normalized = preference.strip().toLowerCase(Locale.ROOT);
        if (!normalized.isEmpty()) {
          totals.merge(normalized, 1, Integer::sum);
        }
      }
    }
    return totals.entrySet().stream()
        .map(entry -> new FoodPreferenceCount(entry.getKey(), entry.getValue()))
        .toList();
  }
}

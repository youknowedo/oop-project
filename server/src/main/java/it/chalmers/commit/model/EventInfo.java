package it.chalmers.commit.model;

import java.util.Objects;

/**
 * What an event tells its guests, apart from the name, description, times and spots. None of it
 * affects how signing up works. The price is in whole kronor, 0 for a free event.
 */
public record EventInfo(
    String summary,
    EventCategory category,
    String location,
    String organizer,
    int price,
    String dressCode,
    boolean includesFood) {

  public EventInfo {
    requireText(summary, "Summary");
    Objects.requireNonNull(category, "Category is required");
    requireText(location, "Location");
    requireText(organizer, "Organizer");
    Objects.requireNonNull(dressCode, "Dress code is required");
    if (price < 0) {
      throw new IllegalArgumentException("Price cannot be negative");
    }
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
  }
}

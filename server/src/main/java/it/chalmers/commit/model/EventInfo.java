package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.Objects;
import org.hibernate.Length;

/**
 * What an event tells its guests, apart from the name, description, times and spots. None of it
 * affects how signing up works. The price is in whole kronor, 0 for a free event and null while it
 * is not decided yet.
 */
@Embeddable
public record EventInfo(
    @Column(nullable = false, length = Length.LONG32) String summary,
    @Enumerated(EnumType.STRING) @Column(nullable = false) EventCategory category,
    @Column(nullable = false, length = Length.LONG32) String location,
    @Column(nullable = false, length = Length.LONG32) String organizer,
    @Column Integer price,
    @Column(name = "dress_code", nullable = false, length = Length.LONG32) String dressCode,
    @Column(name = "includes_food", nullable = false) boolean includesFood) {

  public EventInfo {
    requireText(summary, "Summary");
    Objects.requireNonNull(category, "Category is required");
    requireText(location, "Location");
    requireText(organizer, "Organizer");
    Objects.requireNonNull(dressCode, "Dress code is required");
    if (price != null && price < 0) {
      throw new IllegalArgumentException("Price cannot be negative");
    }
  }

  private static void requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
  }
}

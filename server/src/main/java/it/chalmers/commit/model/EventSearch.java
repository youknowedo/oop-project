package it.chalmers.commit.model;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Matches events against search terms, an optional category and an inclusive start date range. */
public final class EventSearch {
  private static final Pattern WHITESPACE = Pattern.compile("(?U)\\s+");
  private static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");

  private final List<String> terms;
  private final EventCategory category;
  private final LocalDate from;
  private final LocalDate to;

  public EventSearch(String query, String category, String from, String to) {
    this.from = parseDate(from, "from");
    this.to = parseDate(to, "to");
    this.category = parseCategory(category);
    this.terms =
        query == null
            ? List.of()
            : WHITESPACE.splitAsStream(normalize(query)).filter(term -> !term.isEmpty()).toList();
    if (this.from != null && this.to != null && this.from.isAfter(this.to)) {
      throw new IllegalArgumentException("From date must be on or before to date");
    }
  }

  public boolean matches(Event event) {
    return matches(
        event.getDate().toLocalDate(),
        event.getCategory(),
        List.of(event.getName(), event.getDescription()));
  }

  /** Matches an event supplied by the prototype, which stores its timestamps with offsets. */
  public boolean matches(Instant startsAt, String category, List<String> textFields) {
    return matches(startsAt.atZone(STOCKHOLM).toLocalDate(), parseCategory(category), textFields);
  }

  private boolean matches(LocalDate date, EventCategory eventCategory, List<String> textFields) {
    if (category != null && eventCategory != category) {
      return false;
    }

    if ((from != null && date.isBefore(from)) || (to != null && date.isAfter(to))) {
      return false;
    }
    if (terms.isEmpty()) {
      return true;
    }

    String categoryLabel = eventCategory == null ? "" : eventCategory.label();
    String text = normalize(String.join(" ", textFields) + " " + categoryLabel);
    return terms.stream().allMatch(text::contains);
  }

  private static EventCategory parseCategory(String value) {
    return value == null || value.isBlank() ? null : EventCategory.fromValue(value);
  }

  private static LocalDate parseDate(String value, String name) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      LocalDate date = LocalDate.parse(value);
      if (value.length() == 10 && date.getYear() > 0) {
        return date;
      }
    } catch (DateTimeParseException e) {
      // Use the same error for invalid dates and dates outside the four-digit year range.
    }
    throw new IllegalArgumentException("Invalid " + name + " date. Use YYYY-MM-DD");
  }

  private static String normalize(String text) {
    return Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
  }
}

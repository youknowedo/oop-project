package it.chalmers.commit.model;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Matches events against search terms, an optional category and an inclusive start date range. */
public final class EventSearch {
  private static final Pattern WORD_SEPARATOR =
      Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
  private static final ZoneId STOCKHOLM = ZoneId.of("Europe/Stockholm");

  private final List<String> searchWords;
  private final EventCategory selectedCategory;
  private final LocalDate fromDate;
  private final LocalDate toDate;

  public EventSearch(String query, String category, String from, String to) {
    this.fromDate = parseDate(from, "from");
    this.toDate = parseDate(to, "to");
    this.selectedCategory = parseCategory(category);
    this.searchWords = parseSearchWords(query);
    if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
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

  private boolean matches(
      LocalDate startDate, EventCategory eventCategory, List<String> textFields) {
    return matchesFilters(startDate, eventCategory) && matchesText(textFields, eventCategory);
  }

  private boolean matchesFilters(LocalDate startDate, EventCategory eventCategory) {
    if (selectedCategory != null && eventCategory != selectedCategory) {
      return false;
    }
    if (fromDate != null && startDate.isBefore(fromDate)) {
      return false;
    }
    if (toDate != null && startDate.isAfter(toDate)) {
      return false;
    }
    return true;
  }

  private boolean matchesText(List<String> textFields, EventCategory eventCategory) {
    if (searchWords.isEmpty()) {
      return true;
    }

    String categoryLabel = eventCategory == null ? "" : eventCategory.label();
    String searchableText = normalize(String.join(" ", textFields) + " " + categoryLabel);
    for (String word : searchWords) {
      if (!searchableText.contains(word)) {
        return false;
      }
    }
    return true;
  }

  private static List<String> parseSearchWords(String query) {
    if (query == null) {
      return List.of();
    }

    List<String> words = new ArrayList<>();
    for (String word : WORD_SEPARATOR.split(normalize(query))) {
      if (!word.isEmpty()) {
        words.add(word);
      }
    }
    return List.copyOf(words);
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

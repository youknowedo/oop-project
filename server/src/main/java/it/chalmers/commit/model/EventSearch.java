package it.chalmers.commit.model;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Validated search terms, an optional category and an inclusive start date range. */
public final class EventSearch {
  private static final Pattern WORD_SEPARATOR =
      Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

  private final List<String> searchWords;
  private final EventCategory selectedCategory;
  private final LocalDate fromDate;
  private final LocalDate toDate;

  public EventSearch(String query, String category, String from, String to) {
    this.fromDate = parseDate(from, "from");
    this.toDate = parseDate(to, "to");
    this.selectedCategory =
        category == null || category.isBlank() ? null : EventCategory.valueOf(category);
    this.searchWords = parseSearchWords(query);
    if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
      throw new IllegalArgumentException("From date must be on or before to date");
    }
  }

  public List<String> searchWords() {
    return searchWords;
  }

  public EventCategory selectedCategory() {
    return selectedCategory;
  }

  public LocalDate fromDate() {
    return fromDate;
  }

  public LocalDate toDate() {
    return toDate;
  }

  private static List<String> parseSearchWords(String query) {
    if (query == null) {
      return List.of();
    }

    List<String> words = new ArrayList<>();
    for (String word : WORD_SEPARATOR.split(Normalizer.normalize(query, Normalizer.Form.NFC))) {
      if (!word.isEmpty()) {
        words.add(word);
      }
    }
    return List.copyOf(words);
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
}

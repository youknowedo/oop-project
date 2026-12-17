package it.chalmers.commit.view;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The sign-up list as a CSV file for a spreadsheet: one row per registration, attendees first and
 * then the queue, with one column for each question.
 *
 * <p>Swedish Excel expects a semicolon between the columns, since it uses the comma as the decimal
 * mark, and only reads the file as UTF-8 if it starts with a byte order mark. Both are done here.
 * Google Sheets and LibreOffice work out the delimiter by themselves.
 */
public final class RegistrationsCsv {

  private static final String DELIMITER = ";";
  private static final String NEWLINE = "\r\n";
  private static final String BYTE_ORDER_MARK = "﻿";

  private RegistrationsCsv() {}

  public static byte[] of(RegistrationsView view) {
    List<String> header =
        new ArrayList<>(List.of("Status", "Närvaro", "Namn", "Smeknamn", "Matpreferenser"));
    view.questions().forEach(question -> header.add(question.prompt()));

    StringBuilder csv = new StringBuilder(BYTE_ORDER_MARK);
    row(csv, header);
    view.attendees()
        .forEach(
            person ->
                row(
                    csv,
                    cells("Deltar", person.checkedIn() ? "Här" : "", person, view.questions())));
    view.noShows()
        .forEach(person -> row(csv, cells("Deltar", "Uteblev", person, view.questions())));
    view.queue().forEach(person -> row(csv, cells("Kö", "", person, view.questions())));
    return csv.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static List<String> cells(
      String status, String attendance, RegistrationView person, List<QuestionView> questions) {
    List<String> cells =
        new ArrayList<>(
            List.of(
                status,
                attendance,
                person.userName(),
                person.userNick() == null ? "" : person.userNick(),
                String.join(", ", person.foodPreferences())));
    for (QuestionView question : questions) {
      cells.add(String.join(", ", person.answers().getOrDefault(question.id(), List.of())));
    }
    return cells;
  }

  private static void row(StringBuilder csv, List<String> cells) {
    csv.append(cells.stream().map(RegistrationsCsv::escape).collect(Collectors.joining(DELIMITER)))
        .append(NEWLINE);
  }

  /**
   * A cell that starts with one of these is run as a formula by a spreadsheet, so an answer like
   * {@code =HYPERLINK(...)} could do something when the organizer opens the file. A leading
   * apostrophe makes it plain text.
   */
  private static String escape(String value) {
    String text = value;
    if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
      text = "'" + text;
    }
    boolean needsQuotes =
        text.contains(DELIMITER)
            || text.contains(",")
            || text.contains("\"")
            || text.contains("\n")
            || text.contains("\r");
    return needsQuotes ? "\"" + text.replace("\"", "\"\"") + "\"" : text;
  }
}

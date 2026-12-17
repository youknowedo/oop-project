package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import java.util.Comparator;
import java.util.List;

/**
 * One attendee as other users see them: only the nick, which is null if they have opted out of
 * being shown.
 */
public record ParticipantView(String nick) {

  /**
   * The event's attendees by nick, with the hidden ones last. The order says nothing about when
   * anyone signed up, which could otherwise give away who a hidden row is.
   */
  public static List<ParticipantView> of(Event event) {
    return event.getAttendees().stream()
        .map(ParticipantView::of)
        .sorted(
            Comparator.comparing(
                ParticipantView::nick, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
        .toList();
  }

  private static ParticipantView of(Registration registration) {
    return new ParticipantView(
        registration.getUser().isShownInParticipantLists()
            ? registration.getUser().getNick()
            : null);
  }
}

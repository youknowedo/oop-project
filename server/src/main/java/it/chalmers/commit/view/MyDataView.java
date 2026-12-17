package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.PrivacyNotice;
import it.chalmers.commit.model.User;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Everything the app has stored about the current user, for the page where they see their data. The
 * email address is included here although no other route returns it, because it is stored.
 */
public record MyDataView(
    String id,
    String name,
    String nick,
    String email,
    String cid,
    String pictureUrl,
    String role,
    List<String> groups,
    List<String> foodPreferences,
    String consentedAt,
    Integer acceptedNoticeVersion,
    int currentNoticeVersion,
    boolean foodConsent,
    boolean showInParticipantLists,
    List<RegistrationEntry> registrations,
    List<EventEntry> organizedEvents) {

  /** One of the user's registrations: the event and whether they attend or are queued. */
  public record RegistrationEntry(
      String eventId, String eventName, String status, String checkedInAt) {}

  /** An event the user can manage. {@code creator} is true if they created it. */
  public record EventEntry(String eventId, String eventName, boolean creator) {}

  public static MyDataView of(User user, List<Event> events) {
    List<RegistrationEntry> registrations =
        events.stream()
            .flatMap(
                event ->
                    Stream.concat(event.getAttendees().stream(), event.getQueue().stream())
                        .filter(r -> r.getUser().equals(user))
                        .map(
                            r ->
                                new RegistrationEntry(
                                    event.getId(),
                                    event.getName(),
                                    r.getStatus().name(),
                                    r.getCheckedInAt() == null
                                        ? null
                                        : r.getCheckedInAt().toString())))
            .toList();
    List<EventEntry> organized =
        events.stream()
            .filter(event -> event.isOrganizedBy(user))
            .sorted(Comparator.comparing(Event::getName))
            .map(
                event ->
                    new EventEntry(event.getId(), event.getName(), user.equals(event.getPoster())))
            .toList();
    return new MyDataView(
        user.getId(),
        user.getName(),
        user.getNick(),
        user.getEmail().orElse(null),
        user.getCid().orElse(null),
        user.getPictureUrl(),
        user.getRole().name(),
        List.copyOf(user.getGroups()),
        List.copyOf(user.getFoodPreferences()),
        user.getConsentedAt().map(Object::toString).orElse(null),
        user.getNoticeVersion().orElse(null),
        PrivacyNotice.VERSION,
        user.hasFoodConsent(),
        user.isShownInParticipantLists(),
        registrations,
        organized);
  }
}

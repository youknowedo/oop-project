package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.User;
import java.util.Comparator;
import java.util.List;

/** One person who can see and change an event. Only the event's organizers get to see this. */
public record OrganizerView(String id, String name, String nick) {

  public static OrganizerView of(User user) {
    return new OrganizerView(user.getId(), user.getName(), user.getNick());
  }

  public static List<OrganizerView> allOf(Event event) {
    return event.getOrganizers().stream()
        .sorted(Comparator.comparing(User::getName).thenComparing(User::getId))
        .map(OrganizerView::of)
        .toList();
  }
}

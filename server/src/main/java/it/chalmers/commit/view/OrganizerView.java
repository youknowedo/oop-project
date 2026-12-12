package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.User;
import java.util.Comparator;
import java.util.List;

/**
 * One person who can see and change an event, or who could be added to one. Only organizers get to
 * see this. {@code creator} is true for the user who created the event, who cannot be removed.
 */
public record OrganizerView(String id, String name, String nick, boolean creator) {

  public static OrganizerView of(User user) {
    return new OrganizerView(user.getId(), user.getName(), user.getNick(), false);
  }

  public static List<OrganizerView> allOf(Event event) {
    return event.getOrganizers().stream()
        .sorted(Comparator.comparing(User::getName).thenComparing(User::getId))
        .map(
            user ->
                new OrganizerView(
                    user.getId(), user.getName(), user.getNick(), user.equals(event.getPoster())))
        .toList();
  }
}

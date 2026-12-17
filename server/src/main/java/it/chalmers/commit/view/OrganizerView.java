package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.User;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * One person who can see and change an event, or who could be added to one. Only organizers get to
 * see this. {@code creator} is true for the user who created the event, and {@code group} is the
 * name of the organizing group if the user is in it, otherwise null. Neither of them can be
 * removed.
 */
public record OrganizerView(String id, String name, String nick, boolean creator, String group) {

  public static OrganizerView of(User user) {
    return new OrganizerView(user.getId(), user.getName(), user.getNick(), false, null);
  }

  public static List<OrganizerView> allOf(Event event, List<User> groupMembers) {
    Set<User> all = new LinkedHashSet<>(event.getOrganizers());
    all.addAll(groupMembers);
    return all.stream()
        .sorted(Comparator.comparing(User::getName).thenComparing(User::getId))
        .map(
            user ->
                new OrganizerView(
                    user.getId(),
                    user.getName(),
                    user.getNick(),
                    user.equals(event.getPoster()),
                    groupMembers.contains(user) ? event.getInfo().organizer() : null))
        .toList();
  }
}

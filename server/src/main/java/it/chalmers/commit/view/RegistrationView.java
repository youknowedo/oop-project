package it.chalmers.commit.view;

import it.chalmers.commit.model.User;
import java.util.List;

/** One person's registration as the organizer sees it. */
public record RegistrationView(
    String userId, String userName, String userNick, List<String> foodPreferences) {

  public static RegistrationView of(User user) {
    return new RegistrationView(
        user.getId(), user.getName(), user.getNick(), List.copyOf(user.getFoodPreferences()));
  }
}

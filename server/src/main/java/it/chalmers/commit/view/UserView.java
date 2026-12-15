package it.chalmers.commit.view;

import it.chalmers.commit.model.User;
import java.util.List;

/** The JSON shape of a user. */
public record UserView(
    String id,
    String name,
    String nick,
    String role,
    List<String> foodPreferences,
    String pictureUrl,
    boolean noticeAccepted,
    boolean foodConsent) {

  public static UserView of(User user) {
    return new UserView(
        user.getId(),
        user.getName(),
        user.getNick(),
        user.getRole().name(),
        List.copyOf(user.getFoodPreferences()),
        user.getPictureUrl(),
        user.hasAcceptedNotice(),
        user.hasFoodConsent());
  }
}

package it.chalmers.commit.view;

import it.chalmers.commit.model.User;
import java.util.List;

/** The JSON shape of a user. */
public record UserView(
    String id,
    String name,
    String nick,
    String role,
    boolean canOrganize,
    List<String> groups,
    List<String> foodPreferences,
    String pictureUrl,
    boolean noticeAccepted,
    boolean foodConsent,
    boolean showInParticipantLists) {

  public static UserView of(User user) {
    return new UserView(
        user.getId(),
        user.getName(),
        user.getNick(),
        user.getRole().name(),
        user.canOrganize(),
        List.copyOf(user.getGroups()),
        List.copyOf(user.getFoodPreferences()),
        user.getPictureUrl(),
        user.hasAcceptedNotice(),
        user.hasFoodConsent(),
        user.isShownInParticipantLists());
  }
}

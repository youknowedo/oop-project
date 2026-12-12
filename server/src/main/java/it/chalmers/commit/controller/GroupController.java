package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.User;
import it.chalmers.commit.view.GroupView;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The current user's groups in Gamma. They are asked for on every request and never stored, so a
 * change in Gamma shows up directly.
 */
public class GroupController {

  private final CurrentUser currentUser;
  private final Optional<GammaClient> gamma;

  public GroupController(CurrentUser currentUser, Optional<GammaClient> gamma) {
    this.currentUser = currentUser;
    this.gamma = gamma;
  }

  public void register(Router router) {
    router.get(
        "/api/me/groups",
        request -> {
          User user = currentUser.of(request);
          Optional<UUID> gammaId = gammaId(user);
          if (gamma.isEmpty() || gammaId.isEmpty()) {
            return Response.ok(List.of());
          }
          try {
            return Response.ok(
                gamma.get().fetchGroups(gammaId.get()).stream()
                    .map(group -> new GroupView(group.name(), group.superGroup(), group.post()))
                    .toList());
          } catch (IOException e) {
            System.err.println("Gamma group lookup failed: " + e.getMessage());
            throw new HttpException(502, "Could not get the groups from Gamma");
          }
        });
  }

  /** Gamma's user IDs are UUIDs. Other users, such as the dev users, are not in Gamma. */
  private static Optional<UUID> gammaId(User user) {
    try {
      return Optional.of(UUID.fromString(user.getId()));
    } catch (IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}

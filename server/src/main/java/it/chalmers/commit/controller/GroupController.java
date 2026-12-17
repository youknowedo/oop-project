package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.GroupView;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The current user's groups in Gamma. They are asked for on every request, so a change in Gamma
 * shows up directly, and the names are stored since they decide what the user may organize. The
 * user's authorities are refreshed at the same time.
 */
public class GroupController {

  private final CurrentUser currentUser;
  private final Users users;
  private final Optional<GammaClient> gamma;

  public GroupController(CurrentUser currentUser, Users users, Optional<GammaClient> gamma) {
    this.users = users;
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
          refreshAuthorities(user, gamma.get(), gammaId.get());
          try {
            List<GammaClient.Group> groups = gamma.get().fetchGroups(gammaId.get());
            users.update(
                user.getId(), stored -> stored.updateGroups(GammaClient.organizerNames(groups)));
            return Response.ok(
                groups.stream()
                    .map(group -> new GroupView(group.name(), group.superGroup(), group.post()))
                    .toList());
          } catch (IOException e) {
            System.err.println("Gamma group lookup failed: " + e.getMessage());
            throw new HttpException(502, "Could not get the groups from Gamma");
          }
        });
  }

  /** Keeps the stored authorities if Gamma cannot say. The groups are still worth showing then. */
  private void refreshAuthorities(User user, GammaClient client, UUID gammaId)
      throws InterruptedException {
    try {
      client
          .fetchAuthorities(gammaId)
          .ifPresent(
              authorities ->
                  users.update(user.getId(), stored -> stored.updateAuthorities(authorities)));
    } catch (IOException | RuntimeException e) {
      System.err.println("Gamma authority lookup failed: " + e.getMessage());
    }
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

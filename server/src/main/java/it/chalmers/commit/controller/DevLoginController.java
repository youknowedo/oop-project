package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.UserRole;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.view.UserView;
import java.util.List;

/**
 * A fake login for local development: the caller picks one of the dev users and is logged in as
 * them, without any password. Only register it when {@code DEV_LOGIN} is on.
 */
public class DevLoginController {

  /** The body of {@code POST /api/dev/login}. */
  record DevLogin(String userId) {}

  private static final String ORGANIZER_ID = "organizer";
  private static final String STUDENT_ID = "student";
  private static final String ADMIN_ID = "admin";

  /** The IDs of the dev users, the only ones this login accepts. */
  public static final List<String> USER_IDS = List.of(ORGANIZER_ID, STUDENT_ID, ADMIN_ID);

  private final Users users;
  private final SessionCookies cookies;

  public DevLoginController(Users users, SessionCookies cookies) {
    this.users = users;
    this.cookies = cookies;
  }

  /** Stores the dev users that are not stored yet. */
  public void addDevUsers() {
    users.addIfMissing(
        new User(ORGANIZER_ID, "Olivia Organizer", "Olivia", UserRole.ORGANIZER, List.of()));
    users.addIfMissing(new User(STUDENT_ID, "Sam Student", "Sam", UserRole.STUDENT, List.of()));
    users.addIfMissing(new User(ADMIN_ID, "Ada Admin", "Ada", UserRole.ADMIN, List.of()));
  }

  public void register(Router router) {
    router.post(
        "/api/dev/login",
        request -> {
          String userId = request.body(DevLogin.class).userId();
          User user =
              USER_IDS.stream()
                  .filter(id -> id.equals(userId))
                  .findFirst()
                  .flatMap(users::find)
                  .orElseThrow(() -> HttpException.notFound("No dev user with that ID"));
          return cookies.logIn(request, user, Response.ok(UserView.of(user)));
        });
  }
}

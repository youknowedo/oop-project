package it.chalmers.commit.model;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * All users, stored in the database.
 *
 * <p>Each call loads the user again, so the returned object is a copy of what was stored at that
 * moment. Changing it does not save anything; use {@link #update}.
 */
public class Users {

  private final Database database;

  public Users(Database database) {
    this.database = database;
  }

  /** Saves the user, unless one with the same ID is already stored. That one is left as it is. */
  public void addIfMissing(User user) {
    database.inTransaction(
        session -> {
          if (session.find(User.class, user.getId()) == null) {
            session.persist(user);
          }
          return null;
        });
  }

  public Optional<User> find(String id) {
    return database.inTransaction(session -> Optional.ofNullable(session.find(User.class, id)));
  }

  /**
   * Users who can organize events and whose name or nick contains the text, in any letter case, by
   * name. A blank text matches everyone. At most {@code limit} users are returned.
   */
  public List<User> searchOrganizers(String text, int limit) {
    // Percent, underscore and backslash are matched as they are written.
    String pattern =
        "%"
            + text.strip()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_")
            + "%";
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(
                    "select u from User u where (u.role in (:roles) or u.groups is not empty)"
                        + " and (lower(u.name) like :pattern escape '\\'"
                        + " or lower(u.nick) like :pattern escape '\\')"
                        + " order by u.name, u.id",
                    User.class)
                .setParameter("roles", List.of(UserRole.ORGANIZER, UserRole.ADMIN))
                .setParameter("pattern", pattern)
                .setMaxResults(limit)
                .getResultList());
  }

  /** The users who were in the group the last time their groups were fetched from Gamma. */
  public List<User> inGroup(String group) {
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(
                    "select u from User u where :group member of u.groups", User.class)
                .setParameter("group", group)
                .getResultList());
  }

  /**
   * Deletes the user and everything that identifies them: their food preferences, logins and
   * registrations (a freed spot goes to the next in the queue), and their access to events as an
   * organizer. Events they created stay, without a creator, since other people have signed up.
   * Returns whether there was a user with the ID.
   */
  public boolean delete(String id) {
    return database.inTransaction(
        session -> {
          User user = session.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
          if (user == null) {
            return false;
          }
          // Locked in ID order, so two deletions that share events cannot wait for each other.
          List<String> eventIds =
              session
                  .createSelectionQuery(
                      "select e.id from Event e where e.poster = :user"
                          + " or :user member of e.organizers"
                          + " or exists (select 1 from e.registrations r where r.user = :user)"
                          + " order by e.id",
                      String.class)
                  .setParameter("user", user)
                  .getResultList();
          for (String eventId : eventIds) {
            session.find(Event.class, eventId, LockModeType.PESSIMISTIC_WRITE).forget(user);
          }
          session.flush();
          session
              .createMutationQuery("delete from LoginSession s where s.user = :user")
              .setParameter("user", user)
              .executeUpdate();
          session.remove(user);
          return true;
        });
  }

  /**
   * Applies the change to the stored user and saves it, or saves nothing if the change throws.
   * Updates of the same user run one at a time. Returns the changed user, or empty if there is no
   * user with the ID.
   */
  public Optional<User> update(String id, Consumer<User> change) {
    return database.inTransaction(
        session -> {
          User user = session.find(User.class, id, LockModeType.PESSIMISTIC_WRITE);
          if (user != null) {
            change.accept(user);
          }
          return Optional.ofNullable(user);
        });
  }
}

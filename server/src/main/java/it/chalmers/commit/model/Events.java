package it.chalmers.commit.model;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import org.hibernate.Session;

/**
 * All events and their registrations, stored in the database.
 *
 * <p>Each call loads the event again, so the returned object is a copy of what was stored at that
 * moment. Changing it does not save anything; use {@link #update}.
 */
public class Events {

  // Reads everything in one query, so a change committed meanwhile is either seen fully or not at
  // all. For example, a raised capacity is never shown without the people it admitted, or the other
  // way around.
  private static final String SELECT_WITH_REGISTRATIONS =
      "select e from Event e join fetch e.poster"
          + " left join fetch e.registrations r left join fetch r.user";

  private final Database database;

  public Events(Database database) {
    this.database = database;
  }

  /** Saves a new event. Its poster must already be stored. */
  public void add(Event event) {
    database.inTransaction(
        session -> {
          session.persist(event);
          return null;
        });
  }

  public Optional<Event> find(String id) {
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(SELECT_WITH_REGISTRATIONS + " where e.id = :id", Event.class)
                .setParameter("id", id)
                .uniqueResultOptional());
  }

  /** Every event, soonest first. */
  public List<Event> all() {
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(
                    SELECT_WITH_REGISTRATIONS + " order by e.date, e.id", Event.class)
                .getResultList());
  }

  /**
   * Applies the change to the stored event and saves it with its registrations, or saves nothing if
   * the change throws. Changes to the same event run one at a time, so each sees the result of the
   * one before, and two people cannot both get the last spot. Returns the changed event, or empty
   * if there is no event with the ID.
   */
  public Optional<Event> update(String id, Consumer<Event> change) {
    return database.inTransaction(
        session -> {
          Optional<Event> event = lock(session, id);
          event.ifPresent(change);
          return event;
        });
  }

  /**
   * Replaces the event's banner, or removes it if {@code banner} is null. The check runs first, and
   * nothing is saved if it or the event's rules throw. Returns the changed event, or empty if there
   * is no event with the ID.
   */
  public Optional<Event> replaceBanner(String id, Consumer<Event> check, EventBanner banner) {
    return database.inTransaction(
        session -> {
          Optional<Event> event = lock(session, id);
          event.ifPresent(
              stored -> {
                check.accept(stored);
                String previous = stored.getBannerId();
                stored.changeBanner(banner == null ? null : banner.getId());
                if (banner != null) {
                  session.persist(banner);
                }
                removeBanner(session, previous);
              });
          return event;
        });
  }

  public Optional<EventBanner> banner(String bannerId) {
    return database.inTransaction(
        session -> Optional.ofNullable(session.find(EventBanner.class, bannerId)));
  }

  /**
   * Deletes the event if it is a draft and cancels it otherwise. The check runs first, and nothing
   * happens if it throws. Returns the event as it was left, which is still a draft if it was
   * deleted, or empty if there is no event with the ID.
   */
  public Optional<Event> deleteOrCancel(String id, Consumer<Event> check) {
    return database.inTransaction(
        session -> {
          Optional<Event> event = lock(session, id);
          event.ifPresent(
              stored -> {
                check.accept(stored);
                if (stored.getStatus() == EventStatus.DRAFT) {
                  session.remove(stored);
                  removeBanner(session, stored.getBannerId());
                } else {
                  stored.cancelEvent();
                }
              });
          return event;
        });
  }

  // Locks the event's row until the transaction ends. Others that want to change it wait here.
  private static Optional<Event> lock(Session session, String id) {
    return Optional.ofNullable(session.find(Event.class, id, LockModeType.PESSIMISTIC_WRITE));
  }

  // Without reading the image first. Hibernate saves the event's new banner ID before the query.
  private static void removeBanner(Session session, String bannerId) {
    if (bannerId != null) {
      session.flush();
      session
          .createMutationQuery("delete from EventBanner b where b.id = :id")
          .setParameter("id", bannerId)
          .executeUpdate();
    }
  }
}

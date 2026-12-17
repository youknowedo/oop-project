package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.hibernate.LockMode;
import org.hibernate.Session;

/**
 * All events and their registrations, stored in the database.
 *
 * <p>Each call loads the event again, so the returned object is a copy of what was stored at that
 * moment. Changing it does not save anything; use {@link #update}.
 */
public class Events {

  /**
   * Reads everything in one query, so a change committed meanwhile is either seen fully or not at
   * all. For example, a raised capacity is never shown without the people it admitted, or the other
   * way around.
   */
  private static final String SELECT_WITH_REGISTRATIONS =
      "select e from Event e left join fetch e.poster"
          + " left join fetch e.registrations r left join fetch r.user";

  private static final String EVENT_ORDER = " order by e.date, e.id";

  /**
   * These look through associations of their own instead of the fetched r. A condition on r would
   * also leave everyone else's registrations out of the loaded events, and with them the free spots
   * and the queue positions.
   */
  private static final String IS_REGISTERED =
      "exists (select 1 from e.registrations own where own.user.id = :userId"
          + " and own.status in (QUEUED, ATTENDING))";

  /** The same rule as Event.isOrganizedBy. */
  private static final String IS_ORGANIZER =
      "(exists (select 1 from e.organizers o where o.id = :userId)"
          + " or exists (select 1 from User u join u.groups g"
          + " where u.id = :userId and g = e.info.organizer))";

  private static final String EVENT_ORDER_TIEBREAK = ", e.date, e.id";
  private static final String SEARCH_TEXT =
      """
      concat(e.name, ' ', e.description, ' ', e.info.summary, ' ', e.info.location, ' ',
        case e.info.category
          when SITTNING then :sittningLabel
          when PUB then :pubLabel
          when STUDY_LIFE then :studyLifeLabel
        end)
      """;

  /**
   * Use Unicode case conversion even if the database's default locale is C. strpos treats percent
   * and underscore as literal characters, like the search form does.
   */
  private static final String TEXT_MATCH =
      """
       and cast(sql('not exists (
         select 1 from string_to_table(cast(? as text), ?) as terms(word)
         where strpos(lower(normalize(?, NFC) collate pg_catalog."unicode"),
                      lower(terms.word collate pg_catalog."unicode")) = 0
       )', :searchWords, ' ', %s) as Boolean) = true
      """
          .formatted(SEARCH_TEXT);

  private final Database database;
  private AllocationStrategy allocationStrategy = new FirstComeFirstServed();

  public Events(Database database) {
    this.database = database;
  }

  /** Sets the allocation rule used whenever an event is loaded or changed. */
  public void useAllocationStrategy(AllocationStrategy strategy) {
    this.allocationStrategy = Objects.requireNonNull(strategy, "Allocation strategy is required");
  }

  /** Saves a new event. Its poster must already be stored. */
  public void add(Event event) {
    event.useAllocationStrategy(allocationStrategy);
    database.inTransaction(
        session -> {
          session.persist(event);
          return null;
        });
  }

  public Optional<Event> find(String id) {
    return database
        .inTransaction(
            session ->
                session
                    .createSelectionQuery(
                        SELECT_WITH_REGISTRATIONS + " where e.id = :id", Event.class)
                    .setParameter("id", id)
                    .uniqueResultOptional())
        .map(this::configure);
  }

  /** Every event, soonest first. */
  public List<Event> all() {
    return database
        .inTransaction(
            session ->
                session
                    .createSelectionQuery(SELECT_WITH_REGISTRATIONS + EVENT_ORDER, Event.class)
                    .getResultList())
        .stream()
        .map(this::configure)
        .toList();
  }

  /**
   * The events the user attends or is queued for, soonest first, each with all its registrations.
   */
  public List<Event> withRegistrationOf(User user) {
    return involving(user, IS_REGISTERED);
  }

  /** The events the user attends, is queued for or organizes, drafts included, soonest first. */
  public List<Event> withRegistrationOrOrganizer(User user) {
    return involving(user, IS_REGISTERED + " or " + IS_ORGANIZER);
  }

  private List<Event> involving(User user, String condition) {
    return database
        .inTransaction(
            session ->
                session
                    .createSelectionQuery(
                        SELECT_WITH_REGISTRATIONS + " where " + condition + EVENT_ORDER,
                        Event.class)
                    .setParameter("userId", user.getId())
                    .getResultList())
        .stream()
        .map(this::configure)
        .toList();
  }

  /** Public events and, for a signed-in viewer, their own drafts. */
  public List<Event> searchVisibleTo(
      User viewer, EventSearch search, EventPage page, LocalDateTime now) {
    return viewer == null
        ? search(search, page, now, "e.status <> :draft", Map.of("draft", EventStatus.DRAFT))
        : search(
            search,
            page,
            now,
            "(e.status <> :draft or " + IS_ORGANIZER + ")",
            Map.of("draft", EventStatus.DRAFT, "userId", viewer.getId()));
  }

  /** Every organizer's events, including drafts. */
  public List<Event> searchAll(EventSearch search, EventPage page, LocalDateTime now) {
    return search(search, page, now, "true", Map.of());
  }

  /** Events the user organizes, including drafts. */
  public List<Event> searchOwnedBy(
      User organizer, EventSearch search, EventPage page, LocalDateTime now) {
    return search(search, page, now, IS_ORGANIZER, Map.of("userId", organizer.getId()));
  }

  /**
   * The page is picked by ID first. A limit on the query that also reads the registrations would
   * count one row per registration, not one per event.
   *
   * <p>The same rule as EventStatus.atTime, which turns a published event into a finished one.
   *
   * <p>PostgreSQL text cannot contain a NUL character, so such a term can never match.
   */
  private List<Event> search(
      EventSearch search,
      EventPage page,
      LocalDateTime now,
      String access,
      Map<String, Object> accessParams) {
    if (search.searchWords().stream().anyMatch(word -> word.indexOf(0) >= 0)) {
      return List.of();
    }

    StringBuilder hql = new StringBuilder("select e.id from Event e where " + access);
    Map<String, Object> parameters = new HashMap<>(accessParams);
    if (search.selectedCategory() != null) {
      hql.append(" and e.info.category = :category");
      parameters.put("category", search.selectedCategory());
    }
    if (search.fromDate() != null) {
      hql.append(" and e.date >= :fromDate");
      parameters.put("fromDate", search.fromDate().atStartOfDay());
    }
    if (search.toDate() != null) {
      hql.append(" and e.date < :endExclusive");
      parameters.put("endExclusive", search.toDate().plusDays(1).atStartOfDay());
    }
    if (!search.searchWords().isEmpty()) {
      hql.append(TEXT_MATCH);
      parameters.put("searchWords", String.join(" ", search.searchWords()));
      parameters.put("sittningLabel", EventCategory.SITTNING.label());
      parameters.put("pubLabel", EventCategory.PUB.label());
      parameters.put("studyLifeLabel", EventCategory.STUDY_LIFE.label());
    }

    if (page.listedOnly()) {
      hql.append(
          " and e.status not in (:unpublished, :cancelled, :finished)"
              + " and not (e.status = :published and e.endDate <= :now)");
      parameters.put("unpublished", EventStatus.DRAFT);
      parameters.put("cancelled", EventStatus.CANCELLED);
      parameters.put("finished", EventStatus.FINISHED);
      parameters.put("published", EventStatus.PUBLISHED);
      parameters.put("now", now);
    } else if (page.hideFinished()) {
      hql.append(
          " and e.status <> :finished and not (e.status = :published and e.endDate <= :now)");
      parameters.put("finished", EventStatus.FINISHED);
      parameters.put("published", EventStatus.PUBLISHED);
      parameters.put("now", now);
    }

    String order = " order by " + page.sort().order() + EVENT_ORDER_TIEBREAK;
    String statement = hql.append(order).toString();
    return database.inTransaction(
        session -> {
          var idQuery = session.createSelectionQuery(statement, String.class);
          parameters.forEach(idQuery::setParameter);
          idQuery.setFirstResult(page.offset());
          if (page.limit() != null) {
            idQuery.setMaxResults(page.limit());
          }
          List<String> ids = idQuery.getResultList();
          if (ids.isEmpty()) {
            return List.of();
          }
          return session
              .createSelectionQuery(
                  SELECT_WITH_REGISTRATIONS + " where e.id in (:ids)" + order, Event.class)
              .setParameter("ids", ids)
              .getResultList()
              .stream()
              .map(this::configure)
              .toList();
        });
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
          event.ifPresent(this::configure);
          event.ifPresent(change);
          return event;
        });
  }

  /**
   * The events whose signups are open and have not been announced yet, now marked as announced.
   * Each event is returned once, also if several servers ask at the same time, because the mark is
   * set while the event's row is locked.
   */
  public List<Event> claimSignupOpenings(LocalDateTime now) {
    List<String> candidates =
        database.inTransaction(
            session ->
                session
                    .createSelectionQuery(
                        "select e.id from Event e where not e.newTicketsAnnounced"
                            + " and e.status = :published and e.signupDeadline > :now"
                            + " and (e.signupOpens is null or e.signupOpens <= :now)",
                        String.class)
                    .setParameter("published", EventStatus.PUBLISHED)
                    .setParameter("now", now)
                    .getResultList());
    List<Event> claimed = new ArrayList<>();
    for (String id : candidates) {
      AtomicBoolean won = new AtomicBoolean();
      Optional<Event> event =
          update(id, stored -> won.set(stored.claimNewTicketsAnnouncement(now)));
      if (won.get()) {
        event.ifPresent(claimed::add);
      }
    }
    return claimed;
  }

  /**
   * Replaces the event's banner, or removes it if {@code banner} is null. The check runs first, and
   * nothing is saved if it or the event's rules throw. Returns the changed event, or empty if there
   * is no event with the ID.
   */
  public Optional<Event> replaceBanner(
      String id, LocalDateTime now, Consumer<Event> check, EventBanner banner) {
    return database.inTransaction(
        session -> {
          Optional<Event> event = lock(session, id);
          event.ifPresent(
              stored -> {
                check.accept(stored);
                String previous = stored.getBannerId();
                stored.changeBanner(banner == null ? null : banner.getId(), now);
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
  public Optional<Event> deleteOrCancel(String id, LocalDateTime now, Consumer<Event> check) {
    return database.inTransaction(
        session -> {
          Optional<Event> event = lock(session, id);
          event.ifPresent(this::configure);
          event.ifPresent(
              stored -> {
                check.accept(stored);
                if (stored.isDraft()) {
                  session.remove(stored);
                  removeBanner(session, stored.getBannerId());
                } else {
                  stored.cancelEvent(now);
                }
              });
          return event;
        });
  }

  /** Locks the event's row until the transaction ends. Others that want to change it wait here. */
  static Optional<Event> lock(Session session, String id) {
    return Optional.ofNullable(session.find(Event.class, id, LockMode.PESSIMISTIC_WRITE));
  }

  /**
   * Without reading the image first. Hibernate saves the event's new banner ID before the query.
   */
  private static void removeBanner(Session session, String bannerId) {
    if (bannerId != null) {
      session.flush();
      session
          .createMutationQuery("delete from EventBanner b where b.id = :id")
          .setParameter("id", bannerId)
          .executeUpdate();
    }
  }

  private Event configure(Event event) {
    event.useAllocationStrategy(allocationStrategy);
    return event;
  }
}

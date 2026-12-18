package it.chalmers.commit.model;

import it.chalmers.commit.persistence.NotificationSubscriptionEntity;
import it.chalmers.commit.persistence.NotificationSubscriptionId;
import java.time.LocalDateTime;
import java.util.List;

public class NotificationSubscriptions {
  private final Database database;

  public NotificationSubscriptions(Database database) {
    this.database = database;
  }

  public boolean isSubscribed(String userId, String eventId) {
    return database.inTransaction(
        session ->
            session.find(
                    NotificationSubscriptionEntity.class,
                    new NotificationSubscriptionId(userId, eventId))
                != null);
  }

  public boolean updateSubscription(String userId, String eventId, boolean enabled) {
    String sql =
        enabled
            ? """
              insert into notification_subscriptions (user_id, event_id)
              values (:userId, :eventId)
              on conflict (user_id, event_id) do nothing
              """
            : """
              delete from notification_subscriptions
              where user_id = :userId and event_id = :eventId
              """;
    return database.inTransaction(
        session -> {
          // Serialize opt-ins with the announcer so a late request cannot miss the opening.
          if (enabled
              && !Events.lock(session, eventId)
                  .map(event -> event.acceptsSignupReminder(LocalDateTime.now()))
                  .orElse(false)) {
            return false;
          }
          session
              .createNativeMutationQuery(sql)
              .setParameter("userId", userId)
              .setParameter("eventId", eventId)
              .executeUpdate();
          return true;
        });
  }

  public List<String> findSubscriberIds(String eventId) {
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(
                    """
                    select subscription.id.userId
                    from NotificationSubscriptionEntity subscription
                    where subscription.id.eventId = :eventId
                    """,
                    String.class)
                .setParameter("eventId", eventId)
                .getResultList());
  }
}

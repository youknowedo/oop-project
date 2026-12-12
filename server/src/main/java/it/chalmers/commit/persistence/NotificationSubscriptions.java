package it.chalmers.commit.persistence;

import it.chalmers.commit.model.Database;
import it.chalmers.commit.notification.NotificationType;
import java.util.List;

public class NotificationSubscriptions {
  private final Database database;

  public NotificationSubscriptions(Database database) {
    this.database = database;
  }

  public boolean isSubscribed(String userId, NotificationType type) {
    return database.inTransaction(
        session ->
            session.find(
                    NotificationSubscriptionEntity.class,
                    new NotificationSubscriptionId(userId, type))
                != null);
  }

  public void setSubscribed(String userId, NotificationType type, boolean enabled) {
    String sql =
        enabled
            ? """
              insert into notification_subscriptions (user_id, notification_type)
              values (:userId, :type)
              on conflict (user_id, notification_type) do nothing
              """
            : """
              delete from notification_subscriptions
              where user_id = :userId and notification_type = :type
              """;
    database.inTransaction(
        session ->
            session
                .createNativeMutationQuery(sql)
                .setParameter("userId", userId)
                .setParameter("type", type.name())
                .executeUpdate());
  }

  public List<String> findSubscriberIds(NotificationType type) {
    return database.inTransaction(
        session ->
            session
                .createSelectionQuery(
                    """
                    select subscription.id.userId
                    from NotificationSubscriptionEntity subscription
                    where subscription.id.notificationType = :type
                    """,
                    String.class)
                .setParameter("type", type)
                .getResultList());
  }
}

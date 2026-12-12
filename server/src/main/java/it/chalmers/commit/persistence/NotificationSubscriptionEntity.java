package it.chalmers.commit.persistence;

import it.chalmers.commit.notification.NotificationType;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "notification_subscriptions")
public class NotificationSubscriptionEntity {
  @EmbeddedId private NotificationSubscriptionId id;

  protected NotificationSubscriptionEntity() {}

  public NotificationSubscriptionEntity(String userId, NotificationType notificationType) {
    this.id = new NotificationSubscriptionId(userId, notificationType);
  }
}

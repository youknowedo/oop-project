package it.chalmers.commit.persistence;

import it.chalmers.commit.notification.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class NotificationSubscriptionId implements Serializable {
  private static final long serialVersionUID = 1L;

  @Column(name = "user_id", nullable = false, length = 255)
  private String userId;

  @Enumerated(EnumType.STRING)
  @Column(name = "notification_type", nullable = false, length = 64)
  private NotificationType notificationType;

  protected NotificationSubscriptionId() {}

  public NotificationSubscriptionId(String userId, NotificationType notificationType) {
    this.userId = Objects.requireNonNull(userId);
    this.notificationType = Objects.requireNonNull(notificationType);
  }

  @Override
  public boolean equals(Object other) {
    if (!(other instanceof NotificationSubscriptionId id)) {
      return false;
    }
    return Objects.equals(userId, id.userId) && notificationType == id.notificationType;
  }

  @Override
  public int hashCode() {
    return Objects.hash(userId, notificationType);
  }
}

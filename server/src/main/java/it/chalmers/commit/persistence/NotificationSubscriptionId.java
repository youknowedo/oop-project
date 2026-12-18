package it.chalmers.commit.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.Objects;

@Embeddable
public class NotificationSubscriptionId implements Serializable {
  private static final long serialVersionUID = 1L;

  @Column(name = "user_id", nullable = false, length = 255)
  private String userId;

  @Column(name = "event_id", nullable = false, length = 255)
  private String eventId;

  protected NotificationSubscriptionId() {}

  public NotificationSubscriptionId(String userId, String eventId) {
    this.userId = Objects.requireNonNull(userId);
    this.eventId = Objects.requireNonNull(eventId);
  }

  @Override
  public boolean equals(Object other) {
    if (!(other instanceof NotificationSubscriptionId id)) {
      return false;
    }
    return Objects.equals(userId, id.userId) && Objects.equals(eventId, id.eventId);
  }

  @Override
  public int hashCode() {
    return Objects.hash(userId, eventId);
  }
}

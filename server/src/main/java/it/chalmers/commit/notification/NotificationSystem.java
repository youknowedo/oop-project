package it.chalmers.commit.notification;

import java.util.ArrayList;
import java.util.List;

public class NotificationSystem {
  private List<NotificationObserver> observers = new ArrayList<>();

  public void addObserver(NotificationObserver notificationObserver) {
    this.observers.add(notificationObserver);
  }

  public void removeObserver(NotificationObserver notificationObserver) {
    this.observers.remove(notificationObserver);
  }

  public void notifyObserver(Notification notification) {
    for (NotificationObserver observer : observers) {
      observer.onNotification(notification);
    }
  }

  public void notifyAdmitted(String eventName, String userId) {
    notifyObserver(
        new Notification(
            NotificationType.EVENT_ADMITTED,
            userId,
            "You're in!",
            "Your spot at " + eventName + " is confirmed."));
  }
}

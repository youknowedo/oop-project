package it.chalmers.commit.notification;

import java.util.Optional;

public class NotificationDemo {
  private static final String DEMO_USER_ID = "student";

  public static void main(String[] args) {
    NotificationSystem notifications = new NotificationSystem();

    NotificationObserver consoleObserver =
        notification -> {
          System.out.println("Type: " + notification.type());
          System.out.println("Recipient: " + notification.recipientUserId());
          System.out.println("Subject: " + notification.subject());
          System.out.println("Message: " + notification.message());
        };

    notifications.addObserver(consoleObserver);

    if (args.length == 1 && args[0].equals("--email")) {
      String sender = System.getenv("DEMO_GMAIL_ADDRESS");
      String appPassword = System.getenv("DEMO_GMAIL_APP_PASSWORD");
      if (sender == null || sender.isBlank() || appPassword == null || appPassword.isBlank()) {
        throw new IllegalStateException("Set DEMO_GMAIL_ADDRESS and DEMO_GMAIL_APP_PASSWORD");
      }
      notifications.addObserver(
          new EmailNotifier(
              sender,
              appPassword.replace(" ", ""),
              userId -> DEMO_USER_ID.equals(userId) ? Optional.of(sender) : Optional.empty()));
    }

    Notification notification =
        new Notification(
            NotificationType.EVENT_ADMITTED,
            DEMO_USER_ID,
            "You're in!",
            "Your spot at Board Game Night is confirmed.");

    notifications.notifyObserver(notification);
  }
}

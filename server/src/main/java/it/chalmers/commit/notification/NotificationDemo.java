package it.chalmers.commit.notification;

import it.chalmers.commit.Settings;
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
      SmtpEmailSender.Config config =
          Settings.fromEnvironment()
              .smtp()
              .orElseThrow(() -> new IllegalStateException("Set SMTP_HOST and SMTP_FROM"));

      String recipient = System.getenv("DEMO_EMAIL_TO");
      if (recipient == null || recipient.isBlank()) {
        throw new IllegalStateException("Set DEMO_EMAIL_TO");
      }

      notifications.addObserver(
          new EmailNotifier(
              new SmtpEmailSender(config),
              userId ->
                  DEMO_USER_ID.equals(userId) ? Optional.of(recipient.strip()) : Optional.empty()));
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

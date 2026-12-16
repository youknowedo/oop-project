package it.chalmers.commit.notification;

import java.io.IOException;
import java.util.Optional;
import java.util.function.Function;

public class EmailNotifier implements NotificationObserver {
  private static final System.Logger LOGGER = System.getLogger(EmailNotifier.class.getName());

  private final EmailSender emailSender;
  private final Function<String, Optional<String>> findEmailByUserId;

  public EmailNotifier(
      EmailSender emailSender, Function<String, Optional<String>> findEmailByUserId) {
    this.emailSender = emailSender;
    this.findEmailByUserId = findEmailByUserId;
  }

  @Override
  public void onNotification(Notification notification) {
    Optional<String> recipient = findEmailByUserId.apply(notification.recipientUserId());
    if (recipient.isEmpty()) {
      return;
    }

    try {
      emailSender.send(recipient.get(), notification.subject(), notification.message());
    } catch (IOException e) {
      LOGGER.log(System.Logger.Level.WARNING, "Could not send notification email", e);
    }
  }
}

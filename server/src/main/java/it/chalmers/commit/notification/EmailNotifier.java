package it.chalmers.commit.notification;

import jakarta.mail.*;
import jakarta.mail.internet.*;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Function;

public class EmailNotifier implements NotificationObserver {

  private final String sender;
  private final String password;
  private final Function<String, Optional<String>> findEmailByUserId;

  public EmailNotifier(
      String sender, String password, Function<String, Optional<String>> findEmailByUserId) {
    this.sender = sender;
    this.password = password;
    this.findEmailByUserId = findEmailByUserId;
  }

  @Override
  public void onNotification(Notification notification) {
    Optional<String> recipient = findEmailByUserId.apply(notification.recipientUserId());

    if (recipient.isEmpty()) {
      return;
    }

    Properties properties = new Properties();
    properties.put("mail.smtp.host", "smtp.gmail.com");
    properties.put("mail.smtp.port", "587");
    properties.put("mail.smtp.auth", "true");
    properties.put("mail.smtp.starttls.enable", "true");

    Session session =
        Session.getInstance(
            properties,
            new Authenticator() {
              @Override
              protected PasswordAuthentication getPasswordAuthentication() {
                return new PasswordAuthentication(sender, password);
              }
            });

    try {
      Message email = new MimeMessage(session);

      email.setFrom(new InternetAddress(sender));
      email.setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipient.get()));
      email.setSubject(notification.subject());
      email.setText(notification.message());

      Transport.send(email);

    } catch (MessagingException e) {
      e.printStackTrace();
    }
  }
}

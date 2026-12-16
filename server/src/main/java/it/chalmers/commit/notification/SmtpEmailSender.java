package it.chalmers.commit.notification;

import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.util.Properties;

public class SmtpEmailSender implements EmailSender {
  public record Config(
      String host, int port, String username, String password, String from, boolean startTls) {}

  private final Session session;
  private final String from;

  public SmtpEmailSender(Config config) {
    this.from = config.from();

    boolean useAuth = config.username() != null && !config.username().isBlank();

    Properties properties = new Properties();
    properties.setProperty("mail.smtp.host", config.host());
    properties.setProperty("mail.smtp.port", Integer.toString(config.port()));
    properties.setProperty("mail.smtp.auth", Boolean.toString(useAuth));
    properties.setProperty("mail.smtp.starttls.enable", Boolean.toString(config.startTls()));
    properties.setProperty("mail.smtp.starttls.required", Boolean.toString(config.startTls()));
    properties.setProperty("mail.smtp.connectiontimeout", "5000");
    properties.setProperty("mail.smtp.timeout", "10000");
    properties.setProperty("mail.smtp.writetimeout", "10000");

    if (useAuth) {
      this.session =
          Session.getInstance(
              properties,
              new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                  return new PasswordAuthentication(config.username(), config.password());
                }
              });
    } else {
      this.session = Session.getInstance(properties);
    }
  }

  @Override
  public void send(String to, String subject, String body) throws IOException {
    try {
      MimeMessage message = new MimeMessage(session);
      message.setFrom(new InternetAddress(from));
      message.setRecipient(Message.RecipientType.TO, new InternetAddress(to));
      message.setSubject(subject, "UTF-8");
      message.setText(body, "UTF-8");
      Transport.send(message);
    } catch (MessagingException e) {
      throw new IOException("Could not send SMTP email", e);
    }
  }
}

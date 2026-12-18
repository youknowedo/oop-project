package it.chalmers.commit.notification;

import java.io.IOException;

public interface EmailSender {
  void send(String to, String subject, String body) throws IOException;
}

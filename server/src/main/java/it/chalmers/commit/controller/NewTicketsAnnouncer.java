package it.chalmers.commit.controller;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.NotificationSubscriptions;
import it.chalmers.commit.notification.Notification;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.NotificationType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Tells subscribers when signups for an event open. Signups can open without any request being
 * made, when the opening time passes, so this checks the events once a minute. An event published
 * with signups already open is picked up by the same check.
 */
public class NewTicketsAnnouncer {
  private static final System.Logger LOGGER = System.getLogger(NewTicketsAnnouncer.class.getName());

  private final Events events;
  private final NotificationSubscriptions subscriptions;
  private final NotificationSystem notifications;

  public NewTicketsAnnouncer(
      Events events, NotificationSubscriptions subscriptions, NotificationSystem notifications) {
    this.events = events;
    this.subscriptions = subscriptions;
    this.notifications = notifications;
  }

  public void start(ScheduledExecutorService scheduler) {
    scheduler.scheduleWithFixedDelay(this::announce, 0, 1, TimeUnit.MINUTES);
  }

  private void announce() {
    // An exception that escapes would stop all later runs.
    try {
      List<Event> opened = events.claimSignupOpenings(LocalDateTime.now());
      if (opened.isEmpty()) {
        return;
      }
      NotificationType type = NotificationType.NEW_TICKETS;
      List<String> subscriberIds = subscriptions.findSubscriberIds(type);
      for (Event event : opened) {
        for (String userId : subscriberIds) {
          notifications.notifyObserver(
              new Notification(
                  type,
                  userId,
                  "Öppen anmälan för " + event.getName(),
                  "Nu kan du anmäla dig till " + event.getName() + "!"));
        }
      }
    } catch (RuntimeException e) {
      LOGGER.log(System.Logger.Level.ERROR, "Could not announce opened signups", e);
    }
  }
}

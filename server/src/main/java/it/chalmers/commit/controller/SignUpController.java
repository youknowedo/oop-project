package it.chalmers.commit.controller;

import static it.chalmers.commit.controller.EventAccess.requireManagerOf;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.RegistrationStatus;
import it.chalmers.commit.model.User;
import it.chalmers.commit.notification.Notification;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.NotificationType;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.RegistrationsCsv;
import it.chalmers.commit.view.RegistrationsView;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The endpoints for signing up to an event, and for the organizer's list of sign-ups. The rules
 * (capacity, queue, deadlines) live in {@link Event}.
 */
public class SignUpController {

  /** One answer in the body of {@code POST /api/events/{id}/signups}. */
  record AnswerBody(Long questionId, List<String> values) {}

  /**
   * The body of {@code POST /api/events/{id}/signups}. It may be left out for no answers, and the
   * ticket option is only given for an event that has ticket options.
   */
  record SignUpBody(List<AnswerBody> answers, Long ticketOptionId) {}

  /** The body of {@code PUT /api/events/{id}/signups/{userId}/paid}. */
  record PaidBody(boolean paid) {}

  /** Registration IDs in the order shown before and after the organizer moved the rows. */
  record QueueOrderBody(List<Long> expectedOrder, List<Long> newOrder) {}

  private final CurrentUser currentUser;
  private final EventAccess access;
  private final NotificationSystem notifications;

  public SignUpController(
      CurrentUser currentUser, Events events, NotificationSystem notifications) {
    this.currentUser = currentUser;
    this.access = new EventAccess(events);
    this.notifications = notifications;
  }

  public void register(Router router) {
    router.post(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          SignUpBody body = signUpBody(request);
          Map<Long, List<String>> answers = answers(body);
          Event event =
              access.change(
                  request,
                  user,
                  stored ->
                      stored.signUp(user, body.ticketOptionId(), answers, LocalDateTime.now()));
          MyRegistrationView signup =
              MyRegistrationView.of(event, user, LocalDateTime.now()).orElseThrow();
          if (RegistrationStatus.ATTENDING.name().equals(signup.status())) {
            notifications.notifyAdmitted(event.getName(), user.getId());
          }
          return Response.created(signup);
        });

    router.delete(
        "/api/events/{id}/signups/me",
        request -> {
          User user = currentUser.of(request);
          List<String> admittedUserIds = new ArrayList<>();
          Event event =
              access.change(
                  request,
                  user,
                  stored -> admittedUserIds.addAll(stored.cancelSignup(user, LocalDateTime.now())));
          notifications.notifyObserver(
              new Notification(
                  NotificationType.SIGNUP_CANCELLED,
                  user.getId(),
                  "Din anmälan har avbokats",
                  "Din anmälan till " + event.getName() + " har avbokats."));
          for (String userId : admittedUserIds) {
            notifications.notifyAdmitted(event.getName(), userId);
          }
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    router.delete(
        "/api/events/{id}/attendees/{registrationId}",
        request -> removeRegistration(request, Event::getAttendees));
    router.delete(
        "/api/events/{id}/queue/{registrationId}",
        request -> removeRegistration(request, Event::getQueue));

    router.put(
        "/api/events/{id}/queue",
        request -> {
          User user = currentUser.of(request);
          QueueOrderBody body = request.body(QueueOrderBody.class);
          if (body.expectedOrder() == null || body.newOrder() == null) {
            throw HttpException.badRequest("Both queue orders are required");
          }
          access.change(
              request,
              user,
              stored -> {
                requireManagerOf(stored, user);
                stored.reorderQueue(body.expectedOrder(), body.newOrder(), LocalDateTime.now());
              });
          return Response.noContent();
        });

    // Marks whether a guest has paid. The guest is found among the event's registrations, so the
    // user list is not exposed to anyone who only manages this event.
    router.put(
        "/api/events/{id}/signups/{userId}/paid",
        request -> {
          User user = currentUser.of(request);
          PaidBody body = request.body(PaidBody.class);
          String guestId = request.pathParam("userId");
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    User guest = registeredGuest(stored, guestId);
                    stored.markPaid(guest, body.paid());
                  });
          return Response.ok(RegistrationsView.of(event));
        });

    router.post(
        "/api/events/{id}/signups/{userId}/no-show",
        request -> {
          User user = currentUser.of(request);
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.markNoShow(request.pathParam("userId"), LocalDateTime.now());
                  });
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    router.get(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          Event event = access.find(request, user);
          requireManagerOf(event, user);
          return Response.ok(RegistrationsView.of(event));
        });

    // The same list for a spreadsheet. The browser saves it as a file because of the header.
    router.get(
        "/api/events/{id}/signups.csv",
        request -> {
          User user = currentUser.of(request);
          Event event = access.find(request, user);
          requireManagerOf(event, user);
          return Response.file(
                  "text/csv; charset=utf-8", RegistrationsCsv.of(RegistrationsView.of(event)))
              .withHeader("Content-Disposition", "attachment; filename=\"anmalda.csv\"");
        });
  }

  // Match the exact registration because a guest can move between lists or register again.
  private Response removeRegistration(Request request, Function<Event, List<Registration>> list) {
    User user = currentUser.of(request);
    List<String> admittedUserIds = new ArrayList<>();
    Event event =
        access.change(
            request,
            user,
            stored -> {
              requireManagerOf(stored, user);
              Long registrationId = Long.valueOf(request.pathParam("registrationId"));
              Registration registration =
                  list.apply(stored).stream()
                      .filter(entry -> registrationId.equals(entry.getId()))
                      .findFirst()
                      .orElseThrow(() -> HttpException.notFound("Registration not found"));
              admittedUserIds.addAll(
                  stored.cancelSignup(registration.getUser(), LocalDateTime.now()));
            });
    for (String userId : admittedUserIds) {
      notifications.notifyAdmitted(event.getName(), userId);
    }
    return Response.noContent();
  }

  /** The user with the ID, if they attend the event or are in its queue. Otherwise 404. */
  private static User registeredGuest(Event event, String userId) {
    return Stream.concat(event.getAttendees().stream(), event.getQueue().stream())
        .map(Registration::getUser)
        .filter(registered -> registered.getId().equals(userId))
        .findFirst()
        .orElseThrow(() -> HttpException.notFound("Registration not found"));
  }

  /** The answers in a sign-up request, by question ID. No body means no answers. */
  private static SignUpBody signUpBody(Request request) {
    return request.body().length == 0 ? new SignUpBody(null, null) : request.body(SignUpBody.class);
  }

  private static Map<Long, List<String>> answers(SignUpBody body) {
    Map<Long, List<String>> answers = new HashMap<>();
    for (AnswerBody answer : body.answers() == null ? List.<AnswerBody>of() : body.answers()) {
      if (answer == null
          || answer.questionId() == null
          || answer.values() == null
          || answer.values().stream().anyMatch(value -> value == null)) {
        throw HttpException.badRequest("Each answer needs a questionId and values");
      }
      if (answers.put(answer.questionId(), answer.values()) != null) {
        throw HttpException.badRequest("A question can only be answered once");
      }
    }
    return answers;
  }
}

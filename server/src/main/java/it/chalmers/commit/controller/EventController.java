package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventBanner;
import it.chalmers.commit.model.EventCategory;
import it.chalmers.commit.model.EventInfo;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.EventStatus;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.QuestionType;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.RegistrationStatus;
import it.chalmers.commit.model.SignUpQuestion;
import it.chalmers.commit.model.TicketOptionChange;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.Users;
import it.chalmers.commit.notification.Notification;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.NotificationType;
import it.chalmers.commit.persistence.NotificationSubscriptions;
import it.chalmers.commit.view.EventView;
import it.chalmers.commit.view.MyRegistrationView;
import it.chalmers.commit.view.OrganizerView;
import it.chalmers.commit.view.RegistrationsCsv;
import it.chalmers.commit.view.RegistrationsView;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * The event endpoints, including signing up. The rules (capacity, queue, deadlines) live in {@link
 * Event}, so the handlers only check who is allowed, call the model and answer with a view.
 *
 * <p>The server handles requests in parallel, so every change goes through {@link Events}, which
 * runs the changes to one event one at a time. Who is allowed is checked inside the change, against
 * the same stored event that is changed.
 */
public class EventController {

  /** The body of {@code POST /api/events} and {@code PUT /api/events/{id}}. */
  record EventBody(
      String name,
      String description,
      String summary,
      EventCategory category,
      String location,
      String organizer,
      Integer price,
      String dressCode,
      boolean includesFood,
      String paymentInstructions,
      String swishNumber,
      List<TicketOptionBody> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline) {

    EventInfo info() {
      return new EventInfo(
          summary,
          category,
          location,
          organizer,
          price,
          dressCode,
          includesFood,
          paymentInstructions,
          swishNumber);
    }

    List<TicketOptionChange> ticketOptionChanges() {
      return ticketOptions == null
          ? List.of()
          : ticketOptions.stream()
              .map(option -> new TicketOptionChange(option.id(), option.name(), option.price()))
              .toList();
    }
  }

  /** One question in the body of {@code PUT /api/events/{id}/questions}. */
  record QuestionBody(String prompt, QuestionType type, boolean required, List<String> options) {

    SignUpQuestion question() {
      return new SignUpQuestion(prompt, type, required, options);
    }
  }

  /** The body of {@code PUT /api/events/{id}/questions}: all the questions, in order. */
  record QuestionsBody(List<QuestionBody> questions) {}

  /** One answer in the body of {@code POST /api/events/{id}/signups}. */
  record AnswerBody(Long questionId, List<String> values) {}

  /**
   * The body of {@code POST /api/events/{id}/signups}. It may be left out for no answers, and the
   * ticket option is only given for an event that has ticket options.
   */
  record SignUpBody(List<AnswerBody> answers, Long ticketOptionId) {}

  /** One of the ticket options in an {@link EventBody}. The ID is only set for existing ones. */
  record TicketOptionBody(Long id, String name, int price) {}

  /** The body of {@code PUT /api/events/{id}/signups/{userId}/paid}. */
  record PaidBody(boolean paid) {}

  /** Registration IDs in the order shown before and after the organizer moved the rows. */
  record QueueOrderBody(List<Long> expectedOrder, List<Long> newOrder) {}

  private final CurrentUser currentUser;
  private final Events events;
  private final Users users;

  private final NotificationSubscriptions subscriptions;
  private final NotificationSystem notifications;

  public EventController(
      CurrentUser currentUser,
      Users users,
      Events events,
      NotificationSubscriptions subscriptions,
      NotificationSystem notifications) {
    this.currentUser = currentUser;
    this.users = users;
    this.events = events;
    this.subscriptions = subscriptions;
    this.notifications = notifications;
  }

  public void register(Router router) {
    router.get(
        "/api/events",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          EventSearch search = eventSearch(request);
          EventPage page = eventPage(request);
          return Response.ok(
              events.searchVisibleTo(viewer, search, page).stream().map(EventView::of).toList());
        });

    router.post(
        "/api/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireOrganizer(user);
          EventBody body = request.body(EventBody.class);
          Event event =
              new Event(
                  UUID.randomUUID().toString(),
                  user,
                  body.name(),
                  body.description(),
                  body.info(),
                  body.ticketOptionChanges(),
                  body.date(),
                  body.endDate(),
                  body.capacity(),
                  body.signupOpens(),
                  body.signupDeadline());
          events.add(event);
          return Response.created(EventView.of(event));
        });

    router.get(
        "/api/events/{id}",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          return Response.ok(EventView.of(find(request, viewer)));
        });
    router.put(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          EventBody body = request.body(EventBody.class);
          List<String> admittedUserIds = new ArrayList<>();

          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    admittedUserIds.addAll(
                        stored.updateEvent(
                            body.name(),
                            body.description(),
                            body.info(),
                            body.ticketOptionChanges(),
                            body.date(),
                            body.endDate(),
                            body.capacity(),
                            body.signupOpens(),
                            body.signupDeadline()));
                  });

          for (String userId : admittedUserIds) {
            notifyAdmitted(event.getName(), userId);
          }

          return Response.ok(EventView.of(event));
        });

    router.post(
        "/api/events/{id}/publish",
        request -> {
          User user = currentUser.of(request);
          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.publishEvent();
                  });

          if (event.canSignup()) {
            announceNewTickets(event.getName());
          }

          return Response.ok(EventView.of(event));
        });

    router.delete(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          List<String> recipientIds = new ArrayList<>();

          Event event =
              events
                  .deleteOrCancel(
                      request.pathParam("id"),
                      stored -> {
                        requireVisible(stored, user);
                        requireManagerOf(stored, user);

                        if (stored.getStatus() == EventStatus.PUBLISHED) {
                          for (Registration attendee : stored.getAttendees()) {
                            recipientIds.add(attendee.getUser().getId());
                          }
                          for (Registration queued : stored.getQueue()) {
                            recipientIds.add(queued.getUser().getId());
                          }
                        }
                      })
                  .orElseThrow(EventController::eventNotFound);

          if (event.getStatus() == EventStatus.DRAFT) {
            return Response.ok(java.util.Map.of("deleted", true));
          }

          for (String userId : recipientIds) {
            notifications.notifyObserver(
                new Notification(
                    NotificationType.EVENT_CANCELLED,
                    userId,
                    event.getName() + " är inställt",
                    "Eventet " + event.getName() + " har ställts in."));
          }

          return Response.ok(EventView.of(event));
        });

    router.put(
        "/api/events/{id}/banner",
        request -> {
          User user = currentUser.of(request);
          return changeBanner(request, user, new EventBanner(request.body()));
        });

    router.delete(
        "/api/events/{id}/banner", request -> changeBanner(request, currentUser.of(request), null));

    router.get(
        "/api/events/{id}/banner",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          Event event = find(request, viewer);
          EventBanner banner =
              Optional.ofNullable(event.getBannerId())
                  .flatMap(events::banner)
                  .orElseThrow(() -> HttpException.notFound("The event has no banner"));
          return Response.file(banner.getContentType(), banner.getData())
              .withHeader("Cache-Control", "private, max-age=86400")
              .withHeader("X-Content-Type-Options", "nosniff");
        });

    router.get(
        "/api/events/{id}/organizers",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          requireManagerOf(event, user);
          return Response.ok(OrganizerView.allOf(event));
        });

    router.put(
        "/api/events/{id}/organizers/{userId}",
        request -> {
          User user = currentUser.of(request);
          User organizer = organizerToChange(request, user);
          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.addOrganizer(organizer);
                  });
          return Response.ok(OrganizerView.allOf(event));
        });

    router.delete(
        "/api/events/{id}/organizers/{userId}",
        request -> {
          User user = currentUser.of(request);
          User organizer = organizerToChange(request, user);
          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.removeOrganizer(organizer);
                  });
          return Response.ok(OrganizerView.allOf(event));
        });

    router.post(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          SignUpBody body = signUpBody(request);
          Map<Long, List<String>> answers = answers(body);
          Event event =
              change(request, user, stored -> stored.signUp(user, body.ticketOptionId(), answers));
          MyRegistrationView signup = MyRegistrationView.of(event, user).orElseThrow();

          if (RegistrationStatus.ATTENDING.name().equals(signup.status())) {
            notifyAdmitted(event.getName(), user.getId());
          }

          return Response.created(signup);
        });

    // The questions are replaced as a whole, so the organizer's form can always send all of them.
    router.put(
        "/api/events/{id}/questions",
        request -> {
          User user = currentUser.of(request);
          QuestionsBody body = request.body(QuestionsBody.class);
          if (body.questions() == null || body.questions().contains(null)) {
            throw HttpException.badRequest("Questions are required");
          }
          List<SignUpQuestion> questions =
              body.questions().stream().map(QuestionBody::question).toList();
          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.replaceQuestions(questions);
                  });
          return Response.ok(EventView.of(event));
        });

    router.delete(
        "/api/events/{id}/signups/me",
        request -> {
          User user = currentUser.of(request);
          List<String> admittedUserIds = new ArrayList<>();
          Event event =
              change(request, user, stored -> admittedUserIds.addAll(stored.cancelSignup(user)));

          notifications.notifyObserver(
              new Notification(
                  NotificationType.SIGNUP_CANCELLED,
                  user.getId(),
                  "Din anmälan har avbokats",
                  "Din anmälan till " + event.getName() + " har avbokats."));

          for (String userId : admittedUserIds) {
            notifyAdmitted(event.getName(), userId);
          }

          return Response.ok(EventView.of(event));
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
          change(
              request,
              user,
              stored -> {
                requireManagerOf(stored, user);
                stored.reorderQueue(body.expectedOrder(), body.newOrder());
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
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    User guest =
                        Stream.concat(stored.getAttendees().stream(), stored.getQueue().stream())
                            .map(Registration::getUser)
                            .filter(registered -> registered.getId().equals(guestId))
                            .findFirst()
                            .orElseThrow(() -> HttpException.notFound("Registration not found"));
                    stored.markPaid(guest, body.paid());
                  });
          return Response.ok(RegistrationsView.of(event));
        });

    // An organizer removes a guest. The guest is found among the event's registrations, as for
    // paid.
    router.delete(
        "/api/events/{id}/signups/{userId}",
        request -> {
          User user = currentUser.of(request);
          String guestId = request.pathParam("userId");
          Event event =
              change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    User guest =
                        Stream.concat(stored.getAttendees().stream(), stored.getQueue().stream())
                            .map(Registration::getUser)
                            .filter(registered -> registered.getId().equals(guestId))
                            .findFirst()
                            .orElseThrow(() -> HttpException.notFound("Registration not found"));
                    stored.removeGuest(guest);
                  });
          return Response.ok(RegistrationsView.of(event));
        });

    router.get(
        "/api/events/{id}/signups",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          requireManagerOf(event, user);
          return Response.ok(RegistrationsView.of(event));
        });

    // The same list for a spreadsheet. The browser saves it as a file because of the header.
    router.get(
        "/api/events/{id}/signups.csv",
        request -> {
          User user = currentUser.of(request);
          Event event = find(request, user);
          requireManagerOf(event, user);
          return Response.file(
                  "text/csv; charset=utf-8", RegistrationsCsv.of(RegistrationsView.of(event)))
              .withHeader("Content-Disposition", "attachment; filename=\"anmalda.csv\"");
        });
  }

  // Match the exact registration in the confirmed list. A queued guest may since have been
  // admitted, or a person may have cancelled and signed up again.
  private Response removeRegistration(Request request, Function<Event, List<Registration>> list) {
    User user = currentUser.of(request);
    List<String> admittedUserIds = new ArrayList<>();
    Event event =
        change(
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
              admittedUserIds.addAll(stored.cancelSignup(registration.getUser()));
            });
    for (String userId : admittedUserIds) {
      notifyAdmitted(event.getName(), userId);
    }
    return Response.noContent();
  }

  /** The answers in a sign-up request, by question ID. No body means no answers. */
  private static SignUpBody signUpBody(Request request) {
    return request.body().length == 0 ? new SignUpBody(null, null) : request.body(SignUpBody.class);
  }

  private static Map<Long, List<String>> answers(SignUpBody body) {
    Map<Long, List<String>> answers = new HashMap<>();
    for (AnswerBody answer : body.answers() == null ? List.<AnswerBody>of() : body.answers()) {
      if (answer == null || answer.questionId() == null || answer.values() == null) {
        throw HttpException.badRequest("Each answer needs a questionId and values");
      }
      if (answers.put(answer.questionId(), answer.values()) != null) {
        throw HttpException.badRequest("A question can only be answered once");
      }
    }
    return answers;
  }

  static EventSearch eventSearch(Request request) {
    return new EventSearch(
        request.queryParam("q").orElse(null),
        request.queryParam("category").orElse(null),
        request.queryParam("from").orElse(null),
        request.queryParam("to").orElse(null));
  }

  static EventPage eventPage(Request request) {
    return new EventPage(
        request
            .queryParam("sort")
            .filter(sort -> !sort.isBlank())
            .map(sort -> EventPage.Sort.valueOf(sort.toUpperCase(Locale.ROOT).replace('-', '_')))
            .orElse(EventPage.Sort.START_ASC),
        request.queryParam("offset").map(Integer::parseInt).orElse(0),
        request.queryParam("limit").map(Integer::valueOf).orElse(null),
        request.queryParam("listed").map(Boolean::parseBoolean).orElse(false),
        request.queryParam("hideFinished").map(Boolean::parseBoolean).orElse(false));
  }

  /**
   * The user in the path. The caller must manage the event first, so nobody else can find out which
   * IDs belong to users.
   */
  private User organizerToChange(Request request, User caller) {
    requireManagerOf(find(request, caller), caller);
    return users
        .find(request.pathParam("userId"))
        .orElseThrow(() -> HttpException.notFound("User not found"));
  }

  /** Changes the event in the path and saves it, if the user may see it. */
  private Event change(Request request, User user, Consumer<Event> change) {
    return events
        .update(
            request.pathParam("id"),
            event -> {
              requireVisible(event, user);
              change.accept(event);
            })
        .orElseThrow(EventController::eventNotFound);
  }

  /** Replaces or, with null, removes the banner of an event the user manages. */
  private Response changeBanner(Request request, User user, EventBanner banner) {
    Event event =
        events
            .replaceBanner(
                request.pathParam("id"),
                stored -> {
                  requireVisible(stored, user);
                  requireManagerOf(stored, user);
                },
                banner)
            .orElseThrow(EventController::eventNotFound);
    return Response.ok(EventView.of(event));
  }

  /** The event in the path, if the viewer may see it. */
  private Event find(Request request, User viewer) {
    Event event = events.find(request.pathParam("id")).orElseThrow(EventController::eventNotFound);
    requireVisible(event, viewer);
    return event;
  }

  /**
   * A hidden draft answers 404 just like an ID that does not exist, so nobody can tell that it is
   * there.
   */
  private static void requireVisible(Event event, User viewer) {
    if (!event.isVisibleTo(viewer)) {
      throw eventNotFound();
    }
  }

  private static HttpException eventNotFound() {
    return HttpException.notFound("Event not found");
  }

  private static void requireManagerOf(Event event, User user) {
    if (!event.isManagedBy(user)) {
      throw HttpException.forbidden("Only the event's organizer or an admin can do this");
    }
  }

  private void announceNewTickets(String eventName) {
    NotificationType type = NotificationType.NEW_TICKETS;

    for (String userId : subscriptions.findSubscriberIds(type)) {
      notifications.notifyObserver(
          new Notification(
              type,
              userId,
              "Öppen anmälan för " + eventName,
              "Nu kan du anmäla dig till " + eventName + "!"));
    }
  }

  private void notifyAdmitted(String eventName, String userId) {
    notifications.notifyObserver(
        new Notification(
            NotificationType.EVENT_ADMITTED,
            userId,
            "You're in!",
            "Your spot at " + eventName + " is confirmed."));
  }
}

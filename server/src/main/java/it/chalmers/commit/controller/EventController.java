package it.chalmers.commit.controller;

import static it.chalmers.commit.controller.EventAccess.requireManagerOf;
import static it.chalmers.commit.controller.EventAccess.requireVisible;

import it.chalmers.commit.controller.http.HttpException;
import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.controller.http.Response;
import it.chalmers.commit.controller.http.Router;
import it.chalmers.commit.model.AllocationMethod;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventBanner;
import it.chalmers.commit.model.EventCategory;
import it.chalmers.commit.model.EventInfo;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import it.chalmers.commit.model.EventStatus;
import it.chalmers.commit.model.Events;
import it.chalmers.commit.model.NotificationSubscriptions;
import it.chalmers.commit.model.QuestionType;
import it.chalmers.commit.model.SignUpQuestion;
import it.chalmers.commit.model.TicketOptionChange;
import it.chalmers.commit.model.User;
import it.chalmers.commit.notification.Notification;
import it.chalmers.commit.notification.NotificationSystem;
import it.chalmers.commit.notification.NotificationType;
import it.chalmers.commit.view.EventView;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * The endpoints for the events themselves. The rules live in {@link Event}, so the handlers only
 * check who is allowed, call the model and answer with a view. Signing up is in {@link
 * SignUpController} and the organizers are in {@link OrganizerController}.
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
      Integer capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      AllocationMethod allocationStrategy) {

    /** Answers 400 for the fields the model needs to be present. It checks the values itself. */
    void requireComplete() {
      require(description, "Description is required");
      require(category, "Category is required");
      require(dressCode, "Dress code is required");
      require(date, "Event date is required");
      require(endDate, "Event end date is required");
      if (ticketOptions != null && ticketOptions.stream().anyMatch(option -> option == null)) {
        throw HttpException.badRequest("A ticket option cannot be null");
      }
    }

    private static void require(Object value, String message) {
      if (value == null) {
        throw HttpException.badRequest(message);
      }
    }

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
      if (type == null) {
        throw HttpException.badRequest("Question type is required");
      }
      return new SignUpQuestion(prompt, type, required, options);
    }
  }

  /** The body of {@code PUT /api/events/{id}/questions}: all the questions, in order. */
  record QuestionsBody(List<QuestionBody> questions) {}

  /** One of the ticket options in an {@link EventBody}. The ID is only set for existing ones. */
  record TicketOptionBody(Long id, String name, int price) {}

  private final CurrentUser currentUser;
  private final Events events;
  private final EventAccess access;
  private final NotificationSubscriptions subscriptions;
  private final NotificationSystem notifications;

  public EventController(
      CurrentUser currentUser,
      Events events,
      NotificationSubscriptions subscriptions,
      NotificationSystem notifications) {
    this.currentUser = currentUser;
    this.events = events;
    this.access = new EventAccess(events);
    this.subscriptions = subscriptions;
    this.notifications = notifications;
  }

  public void register(Router router) {
    router.get(
        "/api/events",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          EventSearch search = EventQuery.eventSearch(request);
          EventPage page = EventQuery.eventPage(request);
          LocalDateTime now = LocalDateTime.now();
          return Response.ok(
              events.searchVisibleTo(viewer, search, page, now).stream()
                  .map(event -> EventView.of(event, now))
                  .toList());
        });

    router.post(
        "/api/events",
        request -> {
          User user = currentUser.of(request);
          CurrentUser.requireOrganizer(user);
          EventBody body = request.body(EventBody.class);
          body.requireComplete();
          requireOrganizerName(user, body.info());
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
                  body.signupDeadline(),
                  body.allocationStrategy() == null
                      ? AllocationMethod.FIRST_COME_FIRST_SERVED
                      : body.allocationStrategy(),
                  LocalDateTime.now());
          events.add(event);
          return Response.created(EventView.of(event, LocalDateTime.now()));
        });

    router.get(
        "/api/events/{id}",
        request -> {
          User viewer = currentUser.ifLoggedIn(request).orElse(null);
          return Response.ok(EventView.of(access.find(request, viewer), LocalDateTime.now()));
        });

    router.put(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          EventBody body = request.body(EventBody.class);
          body.requireComplete();
          List<String> admittedUserIds = new ArrayList<>();
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    // Another organizer's choice of group can stay as it is.
                    if (!body.info().organizer().equals(stored.getInfo().organizer())) {
                      requireOrganizerName(user, body.info());
                    }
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
                            body.signupDeadline(),
                            body.allocationStrategy(),
                            LocalDateTime.now()));
                  });
          for (String userId : admittedUserIds) {
            notifications.notifyAdmitted(event.getName(), userId);
          }
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    // Creating and publishing are separate steps, so an event starts out as a
    // private draft.
    router.post(
        "/api/events/{id}/publish",
        request -> {
          User user = currentUser.of(request);
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.publishEvent(LocalDateTime.now());
                  });
          if (event.canSignup(LocalDateTime.now())) {
            announceNewTickets(event.getName());
          }
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    router.post(
        "/api/events/{id}/close-signup",
        request -> {
          User user = currentUser.of(request);
          Event event =
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.closeSignup(LocalDateTime.now());
                  });
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    router.delete(
        "/api/events/{id}",
        request -> {
          User user = currentUser.of(request);
          LocalDateTime now = LocalDateTime.now();
          List<String> recipientIds = new ArrayList<>();
          Event event =
              events
                  .deleteOrCancel(
                      request.pathParam("id"),
                      now,
                      stored -> {
                        requireVisible(stored, user);
                        requireManagerOf(stored, user);
                        if (stored.statusAt(now) == EventStatus.PUBLISHED) {
                          stored
                              .getAttendees()
                              .forEach(entry -> recipientIds.add(entry.getUser().getId()));
                          stored
                              .getQueue()
                              .forEach(entry -> recipientIds.add(entry.getUser().getId()));
                        }
                      })
                  .orElseThrow(EventAccess::eventNotFound);
          if (event.isDraft()) {
            return Response.ok(Map.of("deleted", true));
          }
          for (String userId : recipientIds) {
            notifications.notifyObserver(
                new Notification(
                    NotificationType.EVENT_CANCELLED,
                    userId,
                    event.getName() + " är inställt",
                    "Eventet " + event.getName() + " har ställts in."));
          }
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });

    // The body is the image file itself.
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
          Event event = access.find(request, viewer);
          EventBanner banner =
              Optional.ofNullable(event.getBannerId())
                  .flatMap(events::banner)
                  .orElseThrow(() -> HttpException.notFound("The event has no banner"));
          // Private, because a draft's banner is only for its organizer. The web app adds
          // the
          // banner's ID to the URL, so a new banner is not hidden by a cached old one.
          return Response.file(banner.getContentType(), banner.getData())
              .withHeader("Cache-Control", "private, max-age=86400")
              .withHeader("X-Content-Type-Options", "nosniff");
        });

    // The questions are replaced as a whole, so the organizer's form can always
    // send all of them.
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
              access.change(
                  request,
                  user,
                  stored -> {
                    requireManagerOf(stored, user);
                    stored.replaceQuestions(questions, LocalDateTime.now());
                  });
          return Response.ok(EventView.of(event, LocalDateTime.now()));
        });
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

  /** Answers 403 if the user may not put the event's organizer name on an event. */
  private static void requireOrganizerName(User user, EventInfo info) {
    if (!user.canOrganizeAs(info.organizer())) {
      throw HttpException.forbidden("The organizer has to be one of your groups");
    }
  }

  /** Replaces or, with null, removes the banner of an event the user manages. */
  private Response changeBanner(Request request, User user, EventBanner banner) {
    Event event =
        events
            .replaceBanner(
                request.pathParam("id"),
                LocalDateTime.now(),
                stored -> {
                  requireVisible(stored, user);
                  requireManagerOf(stored, user);
                },
                banner)
            .orElseThrow(EventAccess::eventNotFound);
    return Response.ok(EventView.of(event, LocalDateTime.now()));
  }
}

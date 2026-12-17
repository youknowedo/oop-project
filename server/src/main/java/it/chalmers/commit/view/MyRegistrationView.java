package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.RegistrationStatus;
import it.chalmers.commit.model.User;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * One of the current user's registrations. The status is {@code ATTENDING} or {@code QUEUED}, and
 * the queue position (starting at 1) is only set while queued.
 */
public record MyRegistrationView(
    EventView event,
    String status,
    Integer queuePosition,
    TicketOptionView ticket,
    boolean paid,
    boolean showInList) {

  /** The user's registration for the event, or empty if they have none. */
  public static Optional<MyRegistrationView> of(Event event, User user, LocalDateTime now) {
    List<Registration> queue = event.getQueue();
    return Stream.concat(event.getAttendees().stream(), queue.stream())
        .filter(registration -> registration.getUser().getId().equals(user.getId()))
        .findFirst()
        .map(
            registration ->
                new MyRegistrationView(
                    EventView.of(event, now),
                    registration.getStatus().name(),
                    registration.getStatus() == RegistrationStatus.QUEUED
                        ? queue.indexOf(registration) + 1
                        : null,
                    registration.getTicketOption() == null
                        ? null
                        : TicketOptionView.of(registration.getTicketOption()),
                    registration.isPaid(),
                    registration.isShownInList()));
  }
}

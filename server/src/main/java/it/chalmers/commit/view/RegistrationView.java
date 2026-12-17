package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.TicketOption;
import it.chalmers.commit.model.User;
import java.util.List;
import java.util.Map;

/**
 * One person's registration as the organizer sees it. {@code answers} holds the values they gave,
 * by question ID (see {@link RegistrationsView#questions()}). A question they did not answer is
 * left out. The ticket is null for an event without ticket options.
 */
public record RegistrationView(
    String registrationId,
    String userId,
    String userName,
    String userNick,
    List<String> foodPreferences,
    Map<Long, List<String>> answers,
    TicketOptionView ticket,
    boolean paid,
    boolean checkedIn) {

  public static RegistrationView of(Event event, Registration registration) {
    User user = registration.getUser();
    TicketOption ticket = registration.getTicketOption();
    return new RegistrationView(
        registration.getId().toString(),
        user.getId(),
        user.getName(),
        user.getNick(),
        List.copyOf(user.getFoodPreferences()),
        event.answersOf(registration),
        ticket == null ? null : TicketOptionView.of(ticket),
        registration.isPaid(),
        registration.isCheckedIn());
  }
}

package it.chalmers.commit.view;

import it.chalmers.commit.model.Registration;
import it.chalmers.commit.model.TicketOption;

/**
 * One person's registration as the organizer sees it. The ticket is null for an event without any.
 */
public record RegistrationView(
    String userId, String userName, String userNick, TicketOptionView ticket, boolean paid) {

  public static RegistrationView of(Registration registration) {
    TicketOption ticket = registration.getTicketOption();
    return new RegistrationView(
        registration.getUser().getId(),
        registration.getUser().getName(),
        registration.getUser().getNick(),
        ticket == null ? null : TicketOptionView.of(ticket),
        registration.isPaid());
  }
}

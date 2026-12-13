package it.chalmers.commit.view;

import it.chalmers.commit.model.TicketOption;

/** The JSON shape of a ticket option. */
public record TicketOptionView(Long id, String name, int price) {

  public static TicketOptionView of(TicketOption option) {
    return new TicketOptionView(option.getId(), option.getName(), option.getPrice());
  }
}

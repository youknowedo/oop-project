package it.chalmers.commit.view;

import it.chalmers.commit.model.AllocationMethod;
import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.User;
import java.time.LocalDateTime;
import java.util.List;

/** The JSON shape of an event. */
public record EventView(
    String id,
    String name,
    String description,
    String summary,
    String category,
    String location,
    String organizer,
    Integer price,
    String dressCode,
    boolean includesFood,
    String paymentInstructions,
    String swishNumber,
    List<TicketOptionView> ticketOptions,
    LocalDateTime date,
    LocalDateTime endDate,
    LocalDateTime signupOpens,
    LocalDateTime signupDeadline,
    int capacity,
    AllocationMethod allocationStrategy,
    int availableSpots,
    boolean signupOpen,
    boolean signupUpcoming,
    String status,
    List<String> organizerIds,
    String bannerId,
    List<QuestionView> questions) {

  public static EventView of(Event event) {
    return new EventView(
        event.getId(),
        event.getName(),
        event.getDescription(),
        event.getInfo().summary(),
        event.getInfo().category().name(),
        event.getInfo().location(),
        event.getInfo().organizer(),
        event.getInfo().price(),
        event.getInfo().dressCode(),
        event.getInfo().includesFood(),
        event.getInfo().paymentInstructions(),
        event.getInfo().swishNumber(),
        event.getTicketOptions().stream().map(TicketOptionView::of).toList(),
        event.getDate(),
        event.getEndDate(),
        event.getSignupOpens(),
        event.getSignupDeadline(),
        event.getCapacity(),
        event.getAllocationMethod(),
        event.getAvailableSpots(),
        event.canSignup(),
        event.isSignupUpcoming(),
        event.getStatus().name(),
        event.getOrganizers().stream().map(User::getId).sorted().toList(),
        event.getBannerId(),
        event.getQuestions().stream().map(QuestionView::of).toList());
  }
}

package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import java.time.LocalDateTime;

/** The JSON shape of an event. */
public record EventView(
    String id,
    String name,
    String description,
    String summary,
    String category,
    String location,
    String organizer,
    int price,
    String dressCode,
    boolean includesFood,
    LocalDateTime date,
    LocalDateTime endDate,
    LocalDateTime signupDeadline,
    int capacity,
    int availableSpots,
    boolean signupOpen,
    String status,
    String organizerId,
    String bannerId) {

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
        event.getDate(),
        event.getEndDate(),
        event.getSignupDeadline(),
        event.getCapacity(),
        event.getAvailableSpots(),
        event.canSignup(),
        event.getStatus().name(),
        event.getPoster().getId(),
        event.getBannerId());
  }
}

package it.chalmers.commit.view;

import it.chalmers.commit.model.Event;
import it.chalmers.commit.model.EventCategory;
import java.time.LocalDateTime;

/** The JSON shape of an event. */
public record EventView(
    String id,
    String name,
    String description,
    String category,
    LocalDateTime date,
    LocalDateTime endDate,
    LocalDateTime signupDeadline,
    int capacity,
    int availableSpots,
    String status,
    String organizerId) {

  public static EventView of(Event event) {
    EventCategory category = event.getCategory();
    return new EventView(
        event.getId(),
        event.getName(),
        event.getDescription(),
        category == null ? null : category.value(),
        event.getDate(),
        event.getEndDate(),
        event.getSignupDeadline(),
        event.getCapacity(),
        event.getAvailableSpots(),
        event.getStatus().name(),
        event.getPoster().getId());
  }
}

package it.chalmers.commit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EventAllocationTests {

  private static final LocalDateTime START = LocalDateTime.now().plusDays(2);

  @Test
  void newEventsDefaultToFirstComeFirstServed() {
    Event event = event("default", AllocationMethod.FIRST_COME_FIRST_SERVED);

    assertEquals(AllocationMethod.FIRST_COME_FIRST_SERVED, event.getAllocationMethod());
  }

  @Test
  void firstComeFirstServedIgnoresWeightedScores() {
    Event event = event("fcfs", AllocationMethod.FIRST_COME_FIRST_SERVED);
    User firstQueued = user("first");
    User secondQueued = user("second");
    event.signUp(user("attendee"), null, Map.of(), LocalDateTime.now());
    event.signUp(firstQueued, null, Map.of(), LocalDateTime.now());
    event.signUp(secondQueued, null, Map.of(), LocalDateTime.now());
    event.useAllocationStrategy(weightedAgainst(firstQueued));

    assertEquals(
        List.of("first", "second"),
        event.getQueue().stream().map(r -> r.getUser().getId()).toList());
  }

  @Test
  void weightedEventsUseTheExistingWeightedImplementationPerEvent() {
    Event weighted = event("weighted", AllocationMethod.WEIGHTED);
    Event firstComeFirstServed = event("fcfs", AllocationMethod.FIRST_COME_FIRST_SERVED);
    User weightedFirst = user("weighted-first");
    User weightedSecond = user("weighted-second");
    User fcfsFirst = user("fcfs-first");
    User fcfsSecond = user("fcfs-second");
    weighted.signUp(user("weighted-attendee"), null, Map.of(), LocalDateTime.now());
    weighted.signUp(weightedFirst, null, Map.of(), LocalDateTime.now());
    weighted.signUp(weightedSecond, null, Map.of(), LocalDateTime.now());
    firstComeFirstServed.signUp(user("fcfs-attendee"), null, Map.of(), LocalDateTime.now());
    firstComeFirstServed.signUp(fcfsFirst, null, Map.of(), LocalDateTime.now());
    firstComeFirstServed.signUp(fcfsSecond, null, Map.of(), LocalDateTime.now());
    AllocationStrategy strategy = weightedAgainst(weightedFirst, fcfsFirst);
    weighted.useAllocationStrategy(strategy);
    firstComeFirstServed.useAllocationStrategy(strategy);

    assertEquals(
        List.of("weighted-second", "weighted-first"),
        weighted.getQueue().stream().map(r -> r.getUser().getId()).toList());
    assertEquals(
        List.of("fcfs-first", "fcfs-second"),
        firstComeFirstServed.getQueue().stream().map(r -> r.getUser().getId()).toList());
    assertEquals(AllocationMethod.WEIGHTED, weighted.getAllocationMethod());
    assertEquals(
        AllocationMethod.FIRST_COME_FIRST_SERVED, firstComeFirstServed.getAllocationMethod());
  }

  private static AllocationStrategy weightedAgainst(User... users) {
    List<String> penalized = List.of(users).stream().map(User::getId).toList();
    WeightCalculator calculator =
        new WeightCalculator(
            user ->
                penalized.contains(user.getId())
                    ? List.of(
                        new RegistrationHistory.Outcome(
                            RegistrationStatus.NO_SHOW, LocalDateTime.now().minusDays(2), null),
                        new RegistrationHistory.Outcome(
                            RegistrationStatus.NO_SHOW, LocalDateTime.now().minusDays(1), null))
                    : List.of(),
            LocalDateTime::now);
    return new Weighted(calculator);
  }

  private static Event event(String id, AllocationMethod method) {
    User organizer = new User(id + "-organizer", "Organizer", "Org", UserRole.ORGANIZER, List.of());
    List<TicketOptionChange> tickets = List.of();
    Event event =
        method == AllocationMethod.FIRST_COME_FIRST_SERVED
            ? new Event(
                id,
                organizer,
                "Event",
                "",
                new EventInfo(
                    "Summary", EventCategory.PUB, "Here", "Org", 0, "", false, null, null),
                tickets,
                START,
                START.plusHours(1),
                1,
                null,
                null,
                LocalDateTime.now())
            : new Event(
                id,
                organizer,
                "Event",
                "",
                new EventInfo(
                    "Summary", EventCategory.PUB, "Here", "Org", 0, "", false, null, null),
                List.of(),
                START,
                START.plusHours(1),
                1,
                null,
                null,
                method,
                LocalDateTime.now());
    event.publishEvent(LocalDateTime.now());
    return event;
  }

  private static User user(String id) {
    return new User(id, id, id, UserRole.STUDENT, List.of());
  }
}

package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Everyone who has signed up, in order of arrival. Each registration is either queued or attending,
 * so the admitted students and the waiting list are two views of the same list.
 */
public class Registrations {

  private final List<Registration> registrations;
  private final AllocationStrategy strategy;

  /** Works directly on the given list, which holds the registrations in order of arrival. */
  public Registrations(List<Registration> registrations, AllocationStrategy strategy) {
    this.registrations = registrations;
    this.strategy = strategy;
  }

  /**
   * Queues the user with the chosen ticket, if any, and their answers. Rejects a user who is
   * already registered.
   */
  public Registration add(User user, TicketOption ticketOption, Set<SignUpAnswer> answers) {
    if (find(user).isPresent()) {
      throw new IllegalArgumentException("User is already registered or queued");
    }
    Registration registration = new Registration(user, ticketOption, answers);
    registrations.add(registration);
    return registration;
  }

  /** Cancels the user's registration without deleting it. Returns whether they had one. */
  public boolean remove(User user, LocalDateTime now) {
    Optional<Registration> registration = find(user);

    if (registration.isEmpty()) {
      return false;
    }

    registration.get().cancel(now);
    return true;
  }

  /**
   * Deletes every registration the user has, cancelled and no-shows too. Used when their account is
   * deleted, so unlike {@link #remove} it leaves no history behind.
   */
  public void forget(User user) {
    registrations.removeIf(r -> isFor(r, user));
  }

  /** Marks an attending registration as a no-show. */
  public boolean markNoShow(String userId) {
    Optional<Registration> registration =
        registrations.stream()
            .filter(r -> r.getUser().getId().equals(userId))
            .filter(r -> r.getStatus() == RegistrationStatus.ATTENDING)
            .findFirst();
    registration.ifPresent(Registration::markNoShow);
    return registration.isPresent();
  }

  /** The user's 1-based place in the admission order, or empty if they are not queued. */
  public Optional<Integer> positionOf(User user) {
    int index = queue().indexOf(find(user).orElse(null));
    return index < 0 ? Optional.empty() : Optional.of(index + 1);
  }

  /** A read-only view of everyone waiting, in the order they will be admitted. */
  public List<Registration> queue() {
    return Collections.unmodifiableList(strategy.order(withStatus(RegistrationStatus.QUEUED)));
  }

  /** Applies a permutation of the exact queue the organizer started editing. */
  void reorderQueue(List<Long> expectedOrder, List<Long> newOrder) {
    List<Registration> waiting = queue();
    List<Long> current = waiting.stream().map(Registration::getId).toList();
    if (!current.equals(expectedOrder)) {
      throw new IllegalStateException("The queue has changed");
    }

    Map<Long, Integer> positions = new HashMap<>();
    for (int i = 0; i < newOrder.size(); i++) {
      positions.put(newOrder.get(i), i + 1);
    }
    // Check the whole list before changing any registration.
    if (newOrder.size() != waiting.size() || !positions.keySet().containsAll(current)) {
      throw new IllegalArgumentException("Include every queued registration exactly once");
    }
    for (Registration registration : waiting) {
      registration.setQueuePriority(positions.get(registration.getId()));
    }
  }

  /** A read-only view of everyone admitted, in order of arrival. */
  public List<Registration> attendees() {
    return Collections.unmodifiableList(withStatus(RegistrationStatus.ATTENDING));
  }

  /** Admits the first user in the queue and returns their registration. */
  public Optional<Registration> admitNext() {
    Optional<Registration> next = queue().stream().findFirst();
    next.ifPresent(Registration::admit);
    return next;
  }

  /** The user's active registration, queued or attending. */
  public Optional<Registration> find(User user) {
    return registrations.stream()
        .filter(Registration::isActive)
        .filter(r -> isFor(r, user))
        .findFirst();
  }

  // Compare IDs, so two User objects for the same person count as one.
  private static boolean isFor(Registration registration, User user) {
    return registration.getUser().getId().equals(user.getId());
  }

  private List<Registration> withStatus(RegistrationStatus status) {
    return registrations.stream().filter(r -> r.getStatus() == status).toList();
  }
}

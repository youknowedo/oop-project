package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** An event with lifecycle rules, attendee signups and a FIFO waiting queue. */
public final class Event {
  private final String id;
  private final User poster;
  private String name;
  private String description;
  private LocalDateTime date;
  private LocalDateTime endDate;
  private LocalDateTime signupDeadline;
  private int capacity;
  private EventStatus status = EventStatus.DRAFT;

  private final Registrations registrations = new Registrations(new FirstComeFirstServed());

  public Event(
      String id,
      User poster,
      String name,
      String description,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {
    this.id = requireText(id, "ID");
    this.poster = Objects.requireNonNull(poster, "Poster is required");
    this.updateEvent(name, description, date, endDate, capacity, signupDeadline);
  }

  public void cancelEvent() {
    this.status = getStatus().cancel(LocalDateTime.now(), date);
  }

  // Apply the new capacity before promoting waiting guests into available spots.
  // A null deadline means signups remain open until the event starts.
  // dependent on queue
  public void updateEvent(
      String name,
      String description,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {
    EventStatus currentStatus = getStatus();
    LocalDateTime now = LocalDateTime.now();

    currentStatus.requireEditable(now, this.date);

    requireText(name, "Name");
    Objects.requireNonNull(description, "Description is required");
    Objects.requireNonNull(date, "Event date is required");
    Objects.requireNonNull(endDate, "Event end date is required");

    if (!endDate.isAfter(date)) {
      throw new IllegalArgumentException("Event end date must be after the start date");
    }

    LocalDateTime deadline = signupDeadline == null ? date : signupDeadline;

    if (deadline.isAfter(date)) {
      throw new IllegalArgumentException("Signup deadline cannot be after the event starts");
    }

    if (capacity <= 0 || capacity < registrations.attendees().size()) {
      throw new IllegalArgumentException("Capacity must be positive and fit all attendees");
    }

    currentStatus.validateNewStartDate(now, date);

    this.name = name;
    this.description = description;
    this.date = date;
    this.endDate = endDate;
    this.capacity = capacity;
    this.signupDeadline = deadline;
    fillAvailableSpots();
  }

  public void publishEvent() {
    this.status = getStatus().publish(LocalDateTime.now(), date);
  }

  // A draft is private to its organizer. Any other event has been published, so
  // it is public, also
  // after it is cancelled or finished. The viewer is null when nobody is logged
  // in.
  public boolean isVisibleTo(User viewer) {
    return getStatus() != EventStatus.DRAFT || isOrganizedBy(viewer);
  }

  public boolean isOrganizedBy(User user) {
    return poster.equals(user);
  }

  // Only confirmed attendees count toward capacity.
  public int getAvailableSpots() {
    return capacity - registrations.attendees().size();
  }

  public boolean canSignup() {
    return getStatus().canSignup(LocalDateTime.now(), signupDeadline);
  }

  // Join the queue, then admit right away if there is a free spot.
  public Registration signUp(User guest) {
    if (!canSignup()) {
      throw new IllegalStateException("Signups are closed for this event");
    }

    requireUserId(guest);
    Registration registration = registrations.add(guest);
    fillAvailableSpots();
    return registration;
  }

  // Remove the guest's registration and give any freed spot to the next in the
  // queue.
  public void cancelSignup(User guest) {
    if (!getStatus().canCancelSignup(LocalDateTime.now(), date)) {
      throw new IllegalStateException("Signups can only be cancelled before the event starts");
    }

    requireUserId(guest);
    if (!registrations.remove(guest)) {
      throw new IllegalArgumentException("User is not registered or queued");
    }
    fillAvailableSpots();
  }

  // Admit queued guests until all spots are filled or the queue is empty.
  private void fillAvailableSpots() {
    while (getAvailableSpots() > 0 && registrations.admitNext().isPresent()) {
      // admitNext does the work.
    }
  }

  public LocalDateTime checkIn(
      User actor, String submittedValue, LocalDateTime now, CheckInStrategy strategy) {
    requireUserId(actor);
    Objects.requireNonNull(now, "Check-in time is required");
    Objects.requireNonNull(strategy, "Check-in strategy is required");

    String attendeeId =
        strategy
            .verify(actor, id, submittedValue, now)
            .orElseThrow(() -> new IllegalArgumentException("Check-in verification failed"));

    Registration registration =
        registrations
            .findAttendeeById(attendeeId)
            .orElseThrow(() -> new IllegalStateException("Only confirmed attendees can check in"));

    if (registration.getCheckedInAt() != null) {
      return registration.getCheckedInAt();
    }

    if (status.atTime(now, endDate) != EventStatus.PUBLISHED
        || now.isBefore(date)
        || !now.isBefore(endDate)) {
      throw new IllegalStateException("Check-in is closed");
    }

    registration.recordCheckIn(now);
    return now;
  }

  private static void requireUserId(User user) {
    Objects.requireNonNull(user, "User is required");
    // The same user must keep the same ID across instances and signup/cancellation
    // calls.
    requireText(user.getId(), "User ID");
  }

  private static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    return value;
  }

  public String getId() {
    return id;
  }

  public User getPoster() {
    return poster;
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public LocalDateTime getDate() {
    return date;
  }

  public LocalDateTime getEndDate() {
    return endDate;
  }

  public LocalDateTime getSignupDeadline() {
    return signupDeadline;
  }

  public int getCapacity() {
    return capacity;
  }

  public EventStatus getStatus() {
    this.status = this.status.atTime(LocalDateTime.now(), endDate);
    return this.status;
  }

  // Immutable snapshots keep callers from bypassing signup rules.
  public List<Registration> getAttendees() {
    return registrations.attendees();
  }

  // The queue in the order guests will be admitted.
  public List<Registration> getQueue() {
    return registrations.queue();
  }
}

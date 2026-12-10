package it.chalmers.commit.model;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.hibernate.Length;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** An event with lifecycle rules, attendee signups and a FIFO waiting queue. */
@Entity
@Table(name = "events")
public class Event {
  @Id private String id;

  @ManyToOne(optional = false)
  @JoinColumn(
      name = "poster_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "events_poster_id_fkey"))
  private User poster;

  @Column(nullable = false, length = Length.LONG32)
  private String name;

  @Column(nullable = false, length = Length.LONG32)
  private String description;

  @Embedded private EventInfo info;

  @Column(name = "start_date", nullable = false)
  private LocalDateTime date;

  @Column(name = "end_date", nullable = false)
  private LocalDateTime endDate;

  @Column(name = "signup_deadline", nullable = false)
  private LocalDateTime signupDeadline;

  @Column(nullable = false)
  private int capacity;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private EventStatus status = EventStatus.DRAFT;

  // The list behind Registrations, in order of arrival: IDs count up as people sign up. It is
  // loaded with the event, so it can still be read after the transaction has ended. It uses a query
  // of its own, which Events.update relies on to read the list after locking the event.
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @JoinColumn(
      name = "event_id",
      nullable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "registrations_event_id_fkey"))
  @OrderBy("id")
  private List<Registration> registrations = new ArrayList<>();

  // The chosen queue rule is application configuration, not event data stored in the database.
  private transient AllocationStrategy allocationStrategy = new FirstComeFirstServed();

  /** For Hibernate, which fills in the fields itself. */
  protected Event() {}

  public Event(
      String id,
      User poster,
      String name,
      String description,
      EventInfo info,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {
    this.id = requireText(id, "ID");
    this.poster = Objects.requireNonNull(poster, "Poster is required");
    this.updateEvent(name, description, info, date, endDate, capacity, signupDeadline);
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
      EventInfo info,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {
    EventStatus currentStatus = getStatus();
    LocalDateTime now = LocalDateTime.now();

    currentStatus.requireEditable(now, this.date);

    requireText(name, "Name");
    Objects.requireNonNull(description, "Description is required");
    Objects.requireNonNull(info, "Event info is required");
    Objects.requireNonNull(date, "Event date is required");
    Objects.requireNonNull(endDate, "Event end date is required");

    if (!endDate.isAfter(date)) {
      throw new IllegalArgumentException("Event end date must be after the start date");
    }

    LocalDateTime deadline = signupDeadline == null ? date : signupDeadline;

    if (deadline.isAfter(date)) {
      throw new IllegalArgumentException("Signup deadline cannot be after the event starts");
    }

    if (capacity <= 0 || capacity < registrations().attendees().size()) {
      throw new IllegalArgumentException("Capacity must be positive and fit all attendees");
    }

    currentStatus.validateNewStartDate(now, date);

    this.name = name;
    this.description = description;
    this.info = info;
    this.date = date;
    this.endDate = endDate;
    this.capacity = capacity;
    this.signupDeadline = deadline;
    fillAvailableSpots();
  }

  public void publishEvent() {
    this.status = getStatus().publish(LocalDateTime.now(), date);
  }

  // A draft is private to its organizer. Any other event has been published, so it is public, also
  // after it is cancelled or finished. The viewer is null when nobody is logged in.
  public boolean isVisibleTo(User viewer) {
    return getStatus() != EventStatus.DRAFT || isOrganizedBy(viewer);
  }

  public boolean isOrganizedBy(User user) {
    return poster.equals(user);
  }

  // Only confirmed attendees count toward capacity.
  public int getAvailableSpots() {
    return capacity - registrations().attendees().size();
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
    Registration registration = registrations().add(guest);
    fillAvailableSpots();
    return registration;
  }

  // Cancel the guest's registration without deleting its history.
  public void cancelSignup(User guest) {
    if (!getStatus().canCancelSignup(LocalDateTime.now(), date)) {
      throw new IllegalStateException("Signups can only be cancelled before the event starts");
    }

    requireUserId(guest);
    if (!registrations().remove(guest, LocalDateTime.now())) {
      throw new IllegalArgumentException("User is not registered or queued");
    }
    fillAvailableSpots();
  }

  /** Marks an attendee as a no-show after the event has finished. */
  public void markNoShow(String userId) {
    if (getStatus() != EventStatus.FINISHED) {
      throw new IllegalStateException("No-shows can only be marked after the event has finished");
    }
    if (!registrations().markNoShow(userId)) {
      throw new IllegalArgumentException("User is not an attendee at this event");
    }
  }

  // Admit queued guests until all spots are filled or the queue is empty.
  private void fillAvailableSpots() {
    while (getAvailableSpots() > 0 && registrations().admitNext().isPresent()) {
      // admitNext does the work.
    }
  }

  // Made on each use, so it works on the list Hibernate has filled in.
  private Registrations registrations() {
    return new Registrations(registrations, allocationStrategy);
  }

  void useAllocationStrategy(AllocationStrategy strategy) {
    this.allocationStrategy = Objects.requireNonNull(strategy, "Allocation strategy is required");
  }

  private static void requireUserId(User user) {
    Objects.requireNonNull(user, "User is required");
    // The same user must keep the same ID across instances and signup/cancellation calls.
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

  public EventInfo getInfo() {
    return info;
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
    return registrations().attendees();
  }

  /** All registrations, including cancelled and no-show records, for history queries. */
  public List<Registration> getRegistrations() {
    return List.copyOf(registrations);
  }

  // The queue in the order guests will be admitted.
  public List<Registration> getQueue() {
    return registrations().queue();
  }
}

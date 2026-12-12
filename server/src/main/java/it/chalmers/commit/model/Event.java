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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.hibernate.Length;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** An event with lifecycle rules, attendee signups and a FIFO waiting queue. */
@Entity
@Table(name = "events")
public class Event {
  @Id private String id;

  // Null if the user who created the event has deleted their account.
  @ManyToOne
  @JoinColumn(name = "poster_id", foreignKey = @ForeignKey(name = "events_poster_id_fkey"))
  private User poster;

  // Everyone who can see and change the event, the poster included. It is loaded with the event,
  // so it can still be read after the transaction has ended.
  @ManyToMany(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @JoinTable(
      name = "event_organizers",
      joinColumns =
          @JoinColumn(
              name = "event_id",
              foreignKey = @ForeignKey(name = "event_organizers_event_id_fkey")),
      inverseJoinColumns =
          @JoinColumn(
              name = "user_id",
              foreignKey = @ForeignKey(name = "event_organizers_user_id_fkey")))
  private Set<User> organizers = new LinkedHashSet<>();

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

  // Only the ID, so the image itself is read only when someone asks for it. Null without a banner.
  @Column(name = "banner_id")
  private String bannerId;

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
    this.organizers.add(poster);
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

  // Events stores and removes the image the ID belongs to. Null removes the banner.
  void changeBanner(String bannerId) {
    getStatus().requireEditable(LocalDateTime.now(), date);
    this.bannerId = bannerId;
  }

  public void publishEvent() {
    this.status = getStatus().publish(LocalDateTime.now(), date);
  }

  // A draft is private to its organizer and the admins. Any other event has been published, so it
  // is public, also
  // after it is cancelled or finished. The viewer is null when nobody is logged in.
  public boolean isVisibleTo(User viewer) {
    return getStatus() != EventStatus.DRAFT
        || (viewer != null && (viewer.isAdmin() || isOrganizedBy(viewer)));
  }

  /** Whether the user may change the event and see who has signed up. */
  public boolean isManagedBy(User user) {
    return user.isAdmin() || (user.canOrganize() && isOrganizedBy(user));
  }

  public boolean isOrganizedBy(User user) {
    return organizers.contains(user);
  }

  /** Lets another user see and change the event. Adding someone who already can changes nothing. */
  public void addOrganizer(User user) {
    Objects.requireNonNull(user, "User is required");
    if (!user.canOrganize()) {
      throw new IllegalArgumentException("Only organizers can organize events");
    }
    organizers.add(user);
  }

  /** Takes the access away again. The user who created the event always keeps it. */
  public void removeOrganizer(User user) {
    if (user.equals(poster)) {
      throw new IllegalArgumentException("The event's creator cannot be removed");
    }
    organizers.remove(user);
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

  // Remove the guest's registration and give any freed spot to the next in the queue.
  public void cancelSignup(User guest) {
    if (!getStatus().canCancelSignup(LocalDateTime.now(), date)) {
      throw new IllegalStateException("Signups can only be cancelled before the event starts");
    }

    requireUserId(guest);
    if (!registrations().remove(guest)) {
      throw new IllegalArgumentException("User is not registered or queued");
    }
    fillAvailableSpots();
  }

  /**
   * Removes everything that ties the user to the event: their registration, queued or attending,
   * their access as an organizer and being its creator. Used when the user's account is deleted, so
   * unlike {@link #cancelSignup} it works whatever the event's status is. A freed spot goes to the
   * next in the queue.
   */
  void forget(User user) {
    registrations().remove(user);
    organizers.remove(user);
    if (user.equals(poster)) {
      poster = null;
    }
    fillAvailableSpots();
  }

  // Admit queued guests until all spots are filled or the queue is empty.
  private void fillAvailableSpots() {
    while (getAvailableSpots() > 0 && registrations().admitNext().isPresent()) {
      // admitNext does the work.
    }
  }

  // Made on each use, so it works on the list Hibernate has filled in.
  private Registrations registrations() {
    return new Registrations(registrations, new FirstComeFirstServed());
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

  /** The user who created the event, or null if they have deleted their account. */
  public User getPoster() {
    return poster;
  }

  public Set<User> getOrganizers() {
    return Set.copyOf(organizers);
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

  public String getBannerId() {
    return bannerId;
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

  // The queue in the order guests will be admitted.
  public List<Registration> getQueue() {
    return registrations().queue();
  }
}

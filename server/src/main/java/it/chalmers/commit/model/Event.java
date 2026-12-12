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

  @ManyToOne(optional = false)
  @JoinColumn(
      name = "poster_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "events_poster_id_fkey"))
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

  // The tickets guests choose between, in the order they were added. Empty means the event has one
  // price, in info. Loaded with the event, like the registrations.
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @JoinColumn(
      name = "event_id",
      nullable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "ticket_options_event_id_fkey"))
  @OrderBy("id")
  private List<TicketOption> ticketOptions = new ArrayList<>();

  /** For Hibernate, which fills in the fields itself. */
  protected Event() {}

  public Event(
      String id,
      User poster,
      String name,
      String description,
      EventInfo info,
      List<TicketOptionChange> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupDeadline) {
    this.id = requireText(id, "ID");
    this.poster = Objects.requireNonNull(poster, "Poster is required");
    this.organizers.add(poster);
    this.updateEvent(
        name, description, info, ticketOptions, date, endDate, capacity, signupDeadline);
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
      List<TicketOptionChange> ticketOptions,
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

    changeTicketOptions(ticketOptions);
    this.name = name;
    this.description = description;
    // With ticket options, the event's price is the lowest of them, so "from X kr" can be shown.
    this.info =
        ticketOptions.isEmpty()
            ? info
            : info.withPrice(
                this.ticketOptions.stream().mapToInt(TicketOption::getPrice).min().getAsInt());
    this.date = date;
    this.endDate = endDate;
    this.capacity = capacity;
    this.signupDeadline = deadline;
    fillAvailableSpots();
  }

  // Existing options are matched by ID and changed in place, so the guests who chose them keep
  // their choice. An option that is left out can only go if nobody has chosen it. Nothing is
  // changed if any option is rejected.
  private void changeTicketOptions(List<TicketOptionChange> changes) {
    Objects.requireNonNull(changes, "Ticket options are required");
    List<TicketOption> kept = new ArrayList<>();
    for (TicketOptionChange change : changes) {
      if (change.id() == null) {
        continue;
      }
      kept.add(
          ticketOptions.stream()
              .filter(option -> change.id().equals(option.getId()))
              .findFirst()
              .orElseThrow(() -> new IllegalArgumentException("Unknown ticket option")));
    }
    for (TicketOption option : ticketOptions) {
      boolean chosen = registrations.stream().anyMatch(r -> option.equals(r.getTicketOption()));
      if (!kept.contains(option) && chosen) {
        throw new IllegalArgumentException(
            "The ticket \"" + option.getName() + "\" has been chosen, so it cannot be removed");
      }
    }
    // Throws for a blank name or a negative price, before anything is changed.
    for (TicketOptionChange change : changes) {
      new TicketOption(change.name(), change.price());
    }

    ticketOptions.removeIf(option -> !kept.contains(option));
    for (TicketOptionChange change : changes) {
      if (change.id() == null) {
        TicketOption added = new TicketOption(change.name(), change.price());
        ticketOptions.add(added);
      } else {
        TicketOption existing =
            kept.stream().filter(option -> change.id().equals(option.getId())).findFirst().get();
        existing.change(change.name(), change.price());
      }
    }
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
    if (poster.equals(user)) {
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
  // The ticket option is the ID of one of the event's options, or null if it has none.
  public Registration signUp(User guest, Long ticketOptionId) {
    if (!canSignup()) {
      throw new IllegalStateException("Signups are closed for this event");
    }

    requireUserId(guest);
    Registration registration = registrations().add(guest, chooseTicketOption(ticketOptionId));
    fillAvailableSpots();
    return registration;
  }

  private TicketOption chooseTicketOption(Long ticketOptionId) {
    if (ticketOptions.isEmpty()) {
      if (ticketOptionId != null) {
        throw new IllegalArgumentException("The event has no ticket options");
      }
      return null;
    }
    if (ticketOptionId == null) {
      throw new IllegalArgumentException("Choose a ticket");
    }
    return ticketOptions.stream()
        .filter(option -> ticketOptionId.equals(option.getId()))
        .findFirst()
        .orElseThrow(() -> new IllegalArgumentException("Unknown ticket option"));
  }

  /** Marks whether an attending guest has paid. Guests in the queue have nothing to pay yet. */
  public void markPaid(User guest, boolean paid) {
    requireUserId(guest);
    Registration registration =
        registrations()
            .find(guest)
            .orElseThrow(() -> new IllegalArgumentException("User is not registered"));
    if (registration.getStatus() != RegistrationStatus.ATTENDING) {
      throw new IllegalArgumentException("Only attending guests can be marked as paid");
    }
    registration.setPaid(paid);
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

  public List<TicketOption> getTicketOptions() {
    return List.copyOf(ticketOptions);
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

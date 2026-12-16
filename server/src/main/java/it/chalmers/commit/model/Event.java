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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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

  // When signups open. Null means they open as soon as the event is published.
  @Column(name = "signup_opens")
  private LocalDateTime signupOpens;

  @Column(nullable = false)
  private int capacity;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private EventStatus status = EventStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(name = "allocation_strategy", nullable = false, length = 32)
  private AllocationMethod allocationMethod = AllocationMethod.FIRST_COME_FIRST_SERVED;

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

  // The weighted implementation is supplied by Events; the persisted choice is applied per event.
  private transient AllocationStrategy weightedAllocationStrategy = new FirstComeFirstServed();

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

  // What the organizer asks everyone who signs up, in the order they are shown. Loaded with the
  // event like the registrations, and in a query of its own.
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @JoinColumn(
      name = "event_id",
      nullable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "signup_questions_event_id_fkey"))
  @OrderBy("position")
  private List<SignUpQuestion> questions = new ArrayList<>();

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
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline) {
    this(
        id,
        poster,
        name,
        description,
        info,
        ticketOptions,
        date,
        endDate,
        capacity,
        signupOpens,
        signupDeadline,
        AllocationMethod.FIRST_COME_FIRST_SERVED);
  }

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
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      AllocationMethod allocationMethod) {
    this.id = requireText(id, "ID");
    this.poster = Objects.requireNonNull(poster, "Poster is required");
    this.organizers.add(poster);
    this.updateEvent(
        name,
        description,
        info,
        ticketOptions,
        date,
        endDate,
        capacity,
        signupOpens,
        signupDeadline,
        allocationMethod);
  }

  public void cancelEvent() {
    this.status = getStatus().cancel(LocalDateTime.now(), date);
  }

  // Apply the new capacity before promoting waiting guests into available spots.
  // A null deadline means signups remain open until the event starts. A null opening time means
  // they open when the event is published.
  // dependent on queue
  public void updateEvent(
      String name,
      String description,
      EventInfo info,
      List<TicketOptionChange> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline) {
    updateEvent(
        name,
        description,
        info,
        ticketOptions,
        date,
        endDate,
        capacity,
        signupOpens,
        signupDeadline,
        null);
  }

  public void updateEvent(
      String name,
      String description,
      EventInfo info,
      List<TicketOptionChange> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      int capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      AllocationMethod allocationMethod) {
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

    if (signupOpens != null && !signupOpens.isBefore(deadline)) {
      throw new IllegalArgumentException("Signups must open before the signup deadline");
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
    this.signupOpens = signupOpens;
    this.signupDeadline = deadline;
    if (allocationMethod != null) {
      this.allocationMethod = allocationMethod;
    }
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
    return getStatus().canSignup(LocalDateTime.now(), signupOpens, signupDeadline);
  }

  /** Whether signups have not opened yet, so guests can be told when they will. */
  public boolean isSignupUpcoming() {
    return getStatus() == EventStatus.PUBLISHED
        && signupOpens != null
        && LocalDateTime.now().isBefore(signupOpens);
  }

  /** The most questions an event can have. */
  public static final int MAX_QUESTIONS = 20;

  /**
   * Replaces the questions people answer when they sign up. This is only possible while the event
   * can be edited, and not once anyone has signed up, since their answers belong to the old
   * questions. Giving the questions the event already has changes nothing, so a form that always
   * sends them can be saved. Questions are given the position they have in the list.
   */
  public void replaceQuestions(List<SignUpQuestion> newQuestions) {
    Objects.requireNonNull(newQuestions, "Questions are required");
    getStatus().requireEditable(LocalDateTime.now(), date);
    if (newQuestions.size() > MAX_QUESTIONS) {
      throw new IllegalArgumentException(
          "An event can have at most " + MAX_QUESTIONS + " questions");
    }
    if (sameQuestions(newQuestions)) {
      return;
    }
    if (!registrations.isEmpty()) {
      throw new IllegalStateException(
          "The questions cannot change after people have signed up for the event");
    }
    questions.clear();
    for (SignUpQuestion question : newQuestions) {
      question.moveTo(questions.size());
      questions.add(question);
    }
  }

  private boolean sameQuestions(List<SignUpQuestion> others) {
    if (others.size() != questions.size()) {
      return false;
    }
    for (int i = 0; i < others.size(); i++) {
      if (!questions.get(i).sameAs(others.get(i))) {
        return false;
      }
    }
    return true;
  }

  // Join the queue with the answers to the questions (question ID -> chosen values), then admit
  // right away if there is a free spot. The ticket option is the ID of one of the event's options,
  // or null if it has none.
  public Registration signUp(User guest, Long ticketOptionId, Map<Long, List<String>> answers) {
    if (!canSignup()) {
      throw new IllegalStateException("Signups are closed for this event");
    }

    requireUserId(guest);
    Registration registration =
        registrations().add(guest, chooseTicketOption(ticketOptionId), validAnswers(answers));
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

  /**
   * Removes a guest on behalf of the event's organizers, whether they attend or are queued. Unlike
   * {@link #cancelSignup} it works until the event is over, since the guest has not asked for it. A
   * freed spot goes to the next in the queue.
   */
  public void removeGuest(User guest) {
    requireUserId(guest);
    if (!registrations().remove(guest, LocalDateTime.now())) {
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
    registrations().forget(user);
    organizers.remove(user);
    if (user.equals(poster)) {
      poster = null;
    }
    fillAvailableSpots();
  }

  // Checks the answers against the questions and turns them into what is stored.
  private Set<SignUpAnswer> validAnswers(Map<Long, List<String>> answers) {
    Objects.requireNonNull(answers, "Answers are required");
    Set<Long> questionIds = new LinkedHashSet<>();
    questions.forEach(question -> questionIds.add(question.getId()));
    if (!questionIds.containsAll(answers.keySet())) {
      throw new IllegalArgumentException("The answers include a question the event does not have");
    }
    Set<SignUpAnswer> valid = new LinkedHashSet<>();
    for (SignUpQuestion question : questions) {
      List<String> values =
          answers.getOrDefault(question.getId(), List.of()).stream().map(String::strip).toList();
      question.requireValid(values);
      values.forEach(value -> valid.add(new SignUpAnswer(question.getId(), value)));
    }
    return valid;
  }

  /**
   * What the registration's user answered, by question ID. Only the questions they answered are
   * included, in the order of the questions, and a question's values are in the order of its
   * options.
   */
  public Map<Long, List<String>> answersOf(Registration registration) {
    Set<SignUpAnswer> stored = registration.getAnswers();
    Map<Long, List<String>> answers = new LinkedHashMap<>();
    for (SignUpQuestion question : questions) {
      List<String> values =
          stored.stream()
              .filter(answer -> answer.questionId().equals(question.getId()))
              .map(SignUpAnswer::value)
              .sorted(java.util.Comparator.comparingInt(question.getOptions()::indexOf))
              .toList();
      if (!values.isEmpty()) {
        answers.put(question.getId(), values);
      }
    }
    return answers;
  }

  // Admit queued guests until all spots are filled or the queue is empty.
  private void fillAvailableSpots() {
    while (getAvailableSpots() > 0 && registrations().admitNext().isPresent()) {
      // admitNext does the work.
    }
  }

  // Made on each use, so it works on the list Hibernate has filled in.
  private Registrations registrations() {
    AllocationStrategy strategy =
        allocationMethod == AllocationMethod.WEIGHTED
            ? weightedAllocationStrategy
            : new FirstComeFirstServed();
    return new Registrations(registrations, strategy);
  }

  void useAllocationStrategy(AllocationStrategy strategy) {
    this.weightedAllocationStrategy =
        Objects.requireNonNull(strategy, "Allocation strategy is required");
  }

  public AllocationMethod getAllocationMethod() {
    return allocationMethod;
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

  public List<TicketOption> getTicketOptions() {
    return List.copyOf(ticketOptions);
  }

  public LocalDateTime getDate() {
    return date;
  }

  public LocalDateTime getEndDate() {
    return endDate;
  }

  public LocalDateTime getSignupOpens() {
    return signupOpens;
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

  public List<SignUpQuestion> getQuestions() {
    return List.copyOf(questions);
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

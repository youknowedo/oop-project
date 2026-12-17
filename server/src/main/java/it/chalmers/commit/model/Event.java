package it.chalmers.commit.model;

import static it.chalmers.commit.model.Text.requireText;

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
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.hibernate.Length;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** An event with lifecycle rules, attendee signups and a waiting queue. */
@Entity
@Table(name = "events")
public class Event {
  @Id private String id;

  /** Null if the user who created the event has deleted their account. */
  @ManyToOne
  @JoinColumn(name = "poster_id", foreignKey = @ForeignKey(name = "events_poster_id_fkey"))
  private User poster;

  /**
   * Everyone who can see and change the event, the poster included. It is loaded with the event, so
   * it can still be read after the transaction has ended.
   */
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

  /** When signups open. Null means they open as soon as the event is published. */
  @Column(name = "signup_opens")
  private LocalDateTime signupOpens;

  /** The signup opening alert is claimed only once, even if signups close and reopen. */
  @Column(name = "new_tickets_announced", nullable = false)
  private boolean newTicketsAnnounced;

  /** Null means the event has no cap on attendees. */
  @Column private Integer capacity;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private EventStatus status = EventStatus.DRAFT;

  @Enumerated(EnumType.STRING)
  @Column(name = "allocation_strategy", nullable = false, length = 32)
  private AllocationMethod allocationMethod = AllocationMethod.FIRST_COME_FIRST_SERVED;

  /**
   * Only the ID, so the image itself is read only when someone asks for it. Null without a banner.
   */
  @Column(name = "banner_id")
  private String bannerId;

  /**
   * The list behind Registrations, in order of arrival: IDs count up as people sign up. It is
   * loaded with the event, so it can still be read after the transaction has ended. It uses a query
   * of its own, which Events.update relies on to read the list after locking the event.
   */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @JoinColumn(
      name = "event_id",
      nullable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "registrations_event_id_fkey"))
  @OrderBy("id")
  private List<Registration> registrations = new ArrayList<>();

  /**
   * The weighted implementation is supplied by Events; the persisted choice is applied per event.
   */
  private transient AllocationStrategy weightedAllocationStrategy = new FirstComeFirstServed();

  /**
   * The tickets guests choose between, in the order they were added. Empty means the event has one
   * price, in info. Loaded with the event, like the registrations.
   */
  @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @JoinColumn(
      name = "event_id",
      nullable = false,
      updatable = false,
      foreignKey = @ForeignKey(name = "ticket_options_event_id_fkey"))
  @OrderBy("id")
  private List<TicketOption> ticketOptions = new ArrayList<>();

  /**
   * What the organizer asks everyone who signs up, in the order they are shown. Loaded with the
   * event like the registrations, and in a query of its own.
   */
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
      Integer capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      LocalDateTime now) {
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
        AllocationMethod.FIRST_COME_FIRST_SERVED,
        now);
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
      Integer capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      AllocationMethod allocationMethod,
      LocalDateTime now) {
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
        allocationMethod,
        now);
  }

  public void cancelEvent(LocalDateTime now) {
    this.status = statusAt(now).cancel(now, date);
  }

  /**
   * Applies the new capacity before promoting waiting guests into available spots. A null capacity
   * means any number of guests can attend. A null deadline means signups remain open until the
   * event starts. A null opening time means they open when the event is published.
   *
   * <p>With ticket options, the event's price is the lowest of them, so "from X kr" can be shown.
   */
  public List<String> updateEvent(
      String name,
      String description,
      EventInfo info,
      List<TicketOptionChange> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      Integer capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      LocalDateTime now) {
    return updateEvent(
        name,
        description,
        info,
        ticketOptions,
        date,
        endDate,
        capacity,
        signupOpens,
        signupDeadline,
        null,
        now);
  }

  public List<String> updateEvent(
      String name,
      String description,
      EventInfo info,
      List<TicketOptionChange> ticketOptions,
      LocalDateTime date,
      LocalDateTime endDate,
      Integer capacity,
      LocalDateTime signupOpens,
      LocalDateTime signupDeadline,
      AllocationMethod allocationMethod,
      LocalDateTime now) {
    EventStatus currentStatus = statusAt(now);

    currentStatus.requireEditable(now, this.date);

    String validName = requireText(name, "Name");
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

    if (capacity != null && (capacity <= 0 || capacity < registrations().attendees().size())) {
      throw new IllegalArgumentException("Capacity must be positive and fit all attendees");
    }

    currentStatus.validateNewStartDate(now, date);

    changeTicketOptions(ticketOptions);
    this.name = validName;
    this.description = description;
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
    return fillAvailableSpots();
  }

  /**
   * Moves the signup deadline to now, and drops an opening time that has not come yet.
   *
   * <p>Whole minutes, like the times in the edit form. With seconds, an opening time earlier in the
   * same minute would become equal to the deadline when the form sends both back.
   */
  public void closeSignup(LocalDateTime now) {
    statusAt(now).requireEditable(now, date);
    LocalDateTime deadline = now.truncatedTo(ChronoUnit.MINUTES);
    if (deadline.isAfter(date)) {
      throw new IllegalArgumentException("Signup deadline cannot be after the event starts");
    }
    if (signupOpens != null && !signupOpens.isBefore(deadline)) {
      signupOpens = null;
    }
    signupDeadline = deadline;
  }

  /**
   * Existing options are matched by ID and changed in place, so the guests who chose them keep
   * their choice. An option that is left out can only go if nobody has chosen it. Nothing is
   * changed if any option is rejected.
   *
   * <p>Every option is checked before the first one is changed, so a bad one leaves them all as
   * they were.
   */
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
    for (TicketOptionChange change : changes) {
      TicketOption.validate(change.name(), change.price());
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

  /** Events stores and removes the image the ID belongs to. Null removes the banner. */
  void changeBanner(String bannerId, LocalDateTime now) {
    statusAt(now).requireEditable(now, date);
    this.bannerId = bannerId;
  }

  public void publishEvent(LocalDateTime now) {
    this.status = statusAt(now).publish(now, date);
  }

  /**
   * A draft is private to its organizer and the admins. Any other event has been published, so it
   * is public, also after it is cancelled or finished. The viewer is null when nobody is logged in.
   */
  public boolean isVisibleTo(User viewer) {
    return !isDraft() || (viewer != null && (viewer.isAdmin() || isOrganizedBy(viewer)));
  }

  /** Whether the user may change the event and see who has signed up. */
  public boolean isManagedBy(User user) {
    return user.isAdmin() || (user.canOrganize() && isOrganizedBy(user));
  }

  /**
   * Whether the user is one of the event's organizers, either by name or by being in the group that
   * organizes it. The members of the group are not stored on the event, so someone who joins or
   * leaves the group in Gamma gets or loses the access with it.
   */
  public boolean isOrganizedBy(User user) {
    return organizers.contains(user) || user.getGroups().contains(info.organizer());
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

  /** How many more guests can attend, or null if the event has no cap. */
  public Integer getAvailableSpots() {
    return capacity == null ? null : capacity - registrations().attendees().size();
  }

  public boolean canSignup(LocalDateTime now) {
    return statusAt(now).canSignup(now, signupOpens, signupDeadline);
  }

  /**
   * True the first time it is called while signups are open, and false otherwise. The caller that
   * gets true is the one that sends the alert that signups have opened.
   */
  boolean claimNewTicketsAnnouncement(LocalDateTime now) {
    if (newTicketsAnnounced || !canSignup(now)) {
      return false;
    }
    newTicketsAnnounced = true;
    return true;
  }

  boolean acceptsSignupReminder(LocalDateTime now) {
    return !newTicketsAnnounced && isSignupUpcoming(now);
  }

  /** Whether signups have not opened yet, so guests can be told when they will. */
  public boolean isSignupUpcoming(LocalDateTime now) {
    return statusAt(now) == EventStatus.PUBLISHED
        && signupOpens != null
        && now.isBefore(signupOpens);
  }

  /** The most questions an event can have. */
  public static final int MAX_QUESTIONS = 20;

  /**
   * Replaces the questions people answer when they sign up. This is only possible while the event
   * can be edited, and not once anyone has signed up, since their answers belong to the old
   * questions. Giving the questions the event already has changes nothing, so a form that always
   * sends them can be saved. Questions are given the position they have in the list.
   */
  public void replaceQuestions(List<SignUpQuestion> newQuestions, LocalDateTime now) {
    Objects.requireNonNull(newQuestions, "Questions are required");
    statusAt(now).requireEditable(now, date);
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

  /**
   * Join the queue with the answers to the questions ({@code question ID -> chosen values}), then
   * admit right away if there is a free spot. The ticket option is the ID of one of the event's
   * options, or null if it has none.
   */
  public Registration signUp(
      User guest, Long ticketOptionId, Map<Long, List<String>> answers, LocalDateTime now) {
    if (!canSignup(now)) {
      throw new IllegalStateException("Signups are closed for this event");
    }

    requireUserId(guest);
    Registration registration =
        registrations().add(guest, chooseTicketOption(ticketOptionId), validAnswers(answers), now);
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

  /**
   * Marks whether an attending guest has paid. Guests in the queue have nothing to pay yet.
   *
   * <p>A no-show can still owe, or have paid, for their spot.
   */
  public void markPaid(User guest, boolean paid) {
    requireUserId(guest);
    Registration registration =
        registrations()
            .find(guest)
            .or(() -> registrations().findWithStatus(guest.getId(), RegistrationStatus.NO_SHOW))
            .orElseThrow(() -> new IllegalArgumentException("User is not registered"));
    if (registration.getStatus() == RegistrationStatus.QUEUED) {
      throw new IllegalArgumentException("Only attending guests can be marked as paid");
    }
    registration.setPaid(paid);
  }

  private void requireEditableSignups(LocalDateTime now) {
    if (!statusAt(now).canCancelSignup(now, date)) {
      throw new IllegalStateException("Signups can only be changed before the event starts");
    }
  }

  public void reorderQueue(List<Long> expectedOrder, List<Long> newOrder, LocalDateTime now) {
    requireEditableSignups(now);
    registrations().reorderQueue(expectedOrder, newOrder);
  }

  /**
   * Cancels the guest's registration without deleting its history. Any freed spot goes to the next
   * in the queue.
   */
  public List<String> cancelSignup(User guest, LocalDateTime now) {
    requireEditableSignups(now);
    return removeRegistrationOf(guest, now);
  }

  /** Marks an attendee as a no-show after the event has finished. */
  public void markNoShow(String userId, LocalDateTime now) {
    if (statusAt(now) != EventStatus.FINISHED) {
      throw new IllegalStateException("No-shows can only be marked after the event has finished");
    }
    attendeeWith(userId, RegistrationStatus.ATTENDING).markNoShow();
  }

  /** Takes back a no-show mark, so the user counts as an attendee again. */
  public void undoNoShow(String userId, LocalDateTime now) {
    if (statusAt(now) != EventStatus.FINISHED) {
      throw new IllegalStateException("No-shows can only be changed after the event has finished");
    }
    attendeeWith(userId, RegistrationStatus.NO_SHOW).undoNoShow();
  }

  /**
   * Marks everyone with a spot who has not been checked in as a no-show. Refused if nobody has been
   * checked in, since that most likely means attendance was never taken.
   */
  public void markRemainingNoShow(LocalDateTime now) {
    if (statusAt(now) != EventStatus.FINISHED) {
      throw new IllegalStateException("No-shows can only be marked after the event has finished");
    }
    List<Registration> attendees = registrations().attendees();
    if (attendees.stream().noneMatch(Registration::isCheckedIn)) {
      throw new IllegalStateException("Nobody has been checked in at this event");
    }
    attendees.stream().filter(r -> !r.isCheckedIn()).forEach(Registration::markNoShow);
  }

  /**
   * Records that the attendee is at the event. Possible from an hour before the event starts, since
   * doors often open early, and also after it has finished. Someone who was marked as a no-show
   * becomes an attendee again.
   */
  public void checkIn(String userId, LocalDateTime now) {
    requireCheckInOpen(now);
    Registrations all = registrations();
    all.findWithStatus(userId, RegistrationStatus.ATTENDING)
        .or(() -> all.findWithStatus(userId, RegistrationStatus.NO_SHOW))
        .orElseThrow(() -> new IllegalArgumentException("User is not an attendee at this event"))
        .checkIn(now);
  }

  /**
   * Checks in the attendee with the Chalmers ID, if there is one, on the same terms as {@link
   * #checkIn}. Someone who is already checked in stays as they are, and someone in the queue is not
   * let in.
   */
  public CheckIn checkInByCid(String cid, LocalDateTime now) {
    requireCheckInOpen(now);
    String scanned = User.normalizeCid(cid);
    Optional<Registration> found =
        registrations.stream()
            .filter(r -> r.getStatus() != RegistrationStatus.CANCELLED)
            .filter(r -> r.getUser().getCid().filter(scanned::equals).isPresent())
            .findFirst();
    if (found.isEmpty()) {
      return CheckIn.of(CheckIn.Outcome.NOT_SIGNED_UP);
    }
    Registration registration = found.get();
    if (registration.getStatus() == RegistrationStatus.QUEUED) {
      return new CheckIn(CheckIn.Outcome.QUEUED, registration);
    }
    if (registration.isCheckedIn()) {
      return new CheckIn(CheckIn.Outcome.ALREADY_CHECKED_IN, registration);
    }
    registration.checkIn(now);
    return new CheckIn(CheckIn.Outcome.CHECKED_IN, registration);
  }

  public void undoCheckIn(String userId, LocalDateTime now) {
    requireCheckInOpen(now);
    attendeeWith(userId, RegistrationStatus.ATTENDING).undoCheckIn();
  }

  private void requireCheckInOpen(LocalDateTime now) {
    EventStatus current = statusAt(now);
    boolean took = current == EventStatus.PUBLISHED || current == EventStatus.FINISHED;
    if (!took || now.isBefore(date.minusHours(1))) {
      throw new IllegalStateException(
          "Attendees can only be checked in from an hour before the event starts");
    }
  }

  private Registration attendeeWith(String userId, RegistrationStatus status) {
    return registrations()
        .findWithStatus(userId, status)
        .orElseThrow(() -> new IllegalArgumentException("User is not an attendee at this event"));
  }

  private List<String> removeRegistrationOf(User guest, LocalDateTime now) {
    requireUserId(guest);
    if (!registrations().remove(guest, now)) {
      throw new IllegalArgumentException("User is not registered or queued");
    }
    return fillAvailableSpots();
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

  /** Checks the answers against the questions and turns them into what is stored. */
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
              .sorted(Comparator.comparingInt(question.getOptions()::indexOf))
              .toList();
      if (!values.isEmpty()) {
        answers.put(question.getId(), values);
      }
    }
    return answers;
  }

  /** Admit queued guests until all spots are filled or the queue is empty. */
  private List<String> fillAvailableSpots() {
    List<String> admittedUserIds = new ArrayList<>();

    while (capacity == null || getAvailableSpots() > 0) {
      var next = registrations().admitNext();
      if (next.isEmpty()) {
        break;
      }
      admittedUserIds.add(next.get().getUser().getId());
    }

    return admittedUserIds;
  }

  /** Made on each use, so it works on the list Hibernate has filled in. */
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

  /** The same user must keep the same ID across instances and signup/cancellation calls. */
  private static void requireUserId(User user) {
    Objects.requireNonNull(user, "User is required");
    requireText(user.getId(), "User ID");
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

  /** The most guests that can attend, or null if the event has no cap. */
  public Integer getCapacity() {
    return capacity;
  }

  /**
   * The event's status at the given time. A published event is finished from its end time on. That
   * follows from the clock, so it is worked out on every call and never stored: the column says
   * {@code PUBLISHED} until something else changes it.
   */
  public EventStatus statusAt(LocalDateTime now) {
    return status.atTime(now, endDate);
  }

  /** Whether the event has never been published. Time does not change this. */
  public boolean isDraft() {
    return status == EventStatus.DRAFT;
  }

  public List<SignUpQuestion> getQuestions() {
    return List.copyOf(questions);
  }

  /** Immutable snapshots keep callers from bypassing signup rules. */
  public List<Registration> getAttendees() {
    return registrations().attendees();
  }

  /** All registrations, including cancelled and no-show records, for history queries. */
  public List<Registration> getRegistrations() {
    return List.copyOf(registrations);
  }

  /** Everyone who had a spot but was marked as not having shown up. */
  public List<Registration> getNoShows() {
    return registrations().noShows();
  }

  /** The queue in the order guests will be admitted. */
  public List<Registration> getQueue() {
    return registrations().queue();
  }
}

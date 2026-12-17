package it.chalmers.commit.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** One user's place in a {@link Registrations} list, either waiting or admitted. */
@Entity
@Table(name = "registrations")
public class Registration {

  /** Given out by the database, counting up, so it also tells the order of arrival. */
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(optional = false)
  @JoinColumn(
      name = "user_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "registrations_user_id_fkey"))
  private User user;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private RegistrationStatus status = RegistrationStatus.QUEUED;

  @Column(name = "cancelled_at")
  private LocalDateTime cancelledAt;

  @Column(name = "created_at", nullable = false)
  private LocalDateTime createdAt;

  /** Set when an organizer saves the queue. Gaps after cancellations do not affect the order. */
  private Integer priority;

  /** Null when the event has no ticket options. */
  @ManyToOne
  @JoinColumn(
      name = "ticket_option_id",
      foreignKey = @ForeignKey(name = "registrations_ticket_option_id_fkey"))
  private TicketOption ticketOption;

  /** Set by an organizer, who is the one who sees the payment come in. */
  @Column(nullable = false)
  private boolean paid;

  /** When an organizer checked the user in at the event. Null if nobody has. */
  @Column(name = "checked_in_at")
  private LocalDateTime checkedInAt;

  /**
   * The user's answers to the event's questions. Loaded with the registration, so they can be read
   * after the transaction has ended, and in a query of its own that is shared by all registrations
   * loaded at once.
   */
  @ElementCollection(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @CollectionTable(
      name = "signup_answers",
      joinColumns = @JoinColumn(name = "registration_id"),
      foreignKey = @ForeignKey(name = "signup_answers_registration_id_fkey"))
  private Set<SignUpAnswer> answers = new LinkedHashSet<>();

  /** For Hibernate, which fills in the fields itself. */
  protected Registration() {}

  Registration(User user, TicketOption ticketOption, Set<SignUpAnswer> answers, LocalDateTime now) {
    this.user = user;
    this.ticketOption = ticketOption;
    this.answers.addAll(answers);
    this.createdAt = now;
  }

  public Long getId() {
    return id;
  }

  public User getUser() {
    return user;
  }

  public TicketOption getTicketOption() {
    return ticketOption;
  }

  public boolean isPaid() {
    return paid;
  }

  void setPaid(boolean paid) {
    this.paid = paid;
  }

  public RegistrationStatus getStatus() {
    return status;
  }

  int queuePriority() {
    return priority == null ? Integer.MAX_VALUE : priority;
  }

  void setQueuePriority(int priority) {
    this.priority = priority;
  }

  /** The user's answers, one entry per chosen value. {@link Event#answersOf} reads them. */
  Set<SignUpAnswer> getAnswers() {
    return Set.copyOf(answers);
  }

  /** Gives the user a spot. Only {@link Registrations} calls this. */
  void admit() {
    status = RegistrationStatus.ATTENDING;
    priority = null;
  }

  void cancel(LocalDateTime now) {
    this.status = RegistrationStatus.CANCELLED;
    this.cancelledAt = now;
  }

  public LocalDateTime getCancelledAt() {
    return cancelledAt;
  }

  void markNoShow() {
    this.status = RegistrationStatus.NO_SHOW;
    this.checkedInAt = null;
  }

  void undoNoShow() {
    this.status = RegistrationStatus.ATTENDING;
  }

  /** When an organizer checked the user in, or null if nobody has. */
  public LocalDateTime getCheckedInAt() {
    return checkedInAt;
  }

  public boolean isCheckedIn() {
    return checkedInAt != null;
  }

  /** Someone who had been marked as a no-show turned out to be there. */
  void checkIn(LocalDateTime now) {
    this.status = RegistrationStatus.ATTENDING;
    if (checkedInAt == null) {
      this.checkedInAt = now;
    }
  }

  void undoCheckIn() {
    this.checkedInAt = null;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  boolean isActive() {
    return status == RegistrationStatus.QUEUED || status == RegistrationStatus.ATTENDING;
  }
}

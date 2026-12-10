package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** One user's place in a {@link Registrations} list, either waiting or admitted. */
@Entity
@ Table(name = "registrations")

public class Registration {

  // Given out by the database, counting up, so it also tells the order of arrival.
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


  /** For Hibernate, which fills in the fields itself. */
  protected Registration() {}

  Registration(User user) {
    this.user = user;
    this.createdAt = LocalDateTime.now();
  }

  public User getUser() {
    return user;
  }

  public RegistrationStatus getStatus() {
    return status;
  }

  /** Gives the user a spot. Only {@link Registrations} calls this. */
  void admit() {
    status = RegistrationStatus.ATTENDING;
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
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  boolean isActive() {
    return status == RegistrationStatus.QUEUED || status == RegistrationStatus.ATTENDING;
}
}

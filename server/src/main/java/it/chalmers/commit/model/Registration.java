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
import jakarta.persistence.UniqueConstraint;

/** One user's place in a {@link Registrations} list, either waiting or admitted. */
@Entity
@Table(
    name = "registrations",
    uniqueConstraints =
        @UniqueConstraint(
            name = "registrations_event_id_user_id_key",
            columnNames = {"event_id", "user_id"}))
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

  /** For Hibernate, which fills in the fields itself. */
  protected Registration() {}

  Registration(User user) {
    this.user = user;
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
}

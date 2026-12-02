package it.chalmers.commit.model;

import java.time.LocalDateTime;

/** One user's place in a {@link Registrations} list, either waiting or admitted. */
public class Registration {

  private final User user;
  private RegistrationStatus status = RegistrationStatus.QUEUED;

  Registration(User user) {
    this.user = user;
  }

  private LocalDateTime checkedInAt;

  void recordCheckIn(LocalDateTime now) {
    checkedInAt = now;
  }

  public LocalDateTime getCheckedInAt() {
    return checkedInAt;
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

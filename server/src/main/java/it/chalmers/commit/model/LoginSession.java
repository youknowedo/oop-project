package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One login of one user, valid until it expires or is ended. The table is not called "Session",
 * which is what Hibernate calls its own.
 */
@Entity
@Table(name = "login_sessions")
class LoginSession {
  /**
   * Only a hash is stored, so reading the table does not give anyone a token they can log in with.
   */
  @Id
  @Column(name = "token_hash", length = 64)
  private String tokenHash;

  /** Loaded together with the session, so it can still be read after the transaction has ended. */
  @ManyToOne(optional = false)
  @JoinColumn(
      name = "user_id",
      nullable = false,
      foreignKey = @ForeignKey(name = "login_sessions_user_id_fkey"))
  private User user;

  @Column(name = "expires_at", nullable = false)
  private Instant expiresAt;

  /** For Hibernate, which fills in the fields itself. */
  protected LoginSession() {}

  LoginSession(String tokenHash, User user, Instant expiresAt) {
    this.tokenHash = tokenHash;
    this.user = user;
    this.expiresAt = expiresAt;
  }

  boolean isValidAt(Instant now) {
    return now.isBefore(expiresAt);
  }

  User getUser() {
    return user;
  }
}

package it.chalmers.commit.model;

public enum UserRole {
  STUDENT,
  ORGANIZER,
  /** Can do everything an organizer can, and also manage other organizers' events. */
  ADMIN
}

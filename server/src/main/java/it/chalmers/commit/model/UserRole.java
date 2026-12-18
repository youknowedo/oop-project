package it.chalmers.commit.model;

/** The highest of a user's {@link Authority authorities}, or STUDENT if they have none. */
public enum UserRole {
  STUDENT,
  ORGANIZER,
  ADMIN
}

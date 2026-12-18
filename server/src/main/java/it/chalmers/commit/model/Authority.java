package it.chalmers.commit.model;

/** What a user may do in the app beyond signing up for events. Handed out in Gamma. */
public enum Authority {
  ORGANIZER,
  /** Can do everything an organizer can, and also manage other organizers' events. */
  ADMIN
}

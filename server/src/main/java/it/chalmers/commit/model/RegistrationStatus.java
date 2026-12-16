package it.chalmers.commit.model;

public enum RegistrationStatus {
  /** Waiting for a spot. */
  QUEUED,
  /** Has a spot. */
  ATTENDING,
  /** Has cancelled the registration */
  CANCELLED,
  /** Did not attend the event */
  NO_SHOW
}

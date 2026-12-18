package it.chalmers.commit.model;

/**
 * What happened when a code was scanned at the door. The registration is null when the code did not
 * lead to one.
 */
public record CheckIn(Outcome outcome, Registration registration) {

  public enum Outcome {
    /** The guest has a spot and is now checked in. */
    CHECKED_IN,
    /** The guest has a spot, but was checked in before. */
    ALREADY_CHECKED_IN,
    /** The guest has signed up, but is still in the queue. */
    QUEUED,
    /** Nobody with the code's Chalmers ID has signed up for the event. */
    NOT_SIGNED_UP,
    /** The code is from the kårapp, but its time has run out. */
    EXPIRED,
    /** The code is not one from the kårapp. */
    INVALID
  }

  public static CheckIn of(Outcome outcome) {
    return new CheckIn(outcome, null);
  }
}

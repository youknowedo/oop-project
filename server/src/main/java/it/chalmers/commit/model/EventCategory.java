package it.chalmers.commit.model;

/** What kind of event it is, so users can tell them apart and filter on it. */
public enum EventCategory {
  /** A formal dinner with songs. */
  SITTNING("Sittning"),
  /** Pubs and hanging out. */
  PUB("Pub & häng"),
  /** Studying and everyday student life. */
  STUDY_LIFE("Studieliv");

  private final String label;

  EventCategory(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}

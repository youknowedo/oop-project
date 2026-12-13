package it.chalmers.commit.model;

/** The kinds of question an organizer can ask when people sign up. */
public enum QuestionType {
  /** Free text. */
  TEXT,
  /** Exactly one of the question's options. */
  SINGLE_CHOICE,
  /** One or more of the question's options. */
  MULTIPLE_CHOICE,
  /** A whole number from 1 to 5. */
  SCALE,
  /** Free text that is put together one letter at a time from dropdowns, for fun. */
  SCRAMBLED;

  boolean hasOptions() {
    return this == SINGLE_CHOICE || this == MULTIPLE_CHOICE;
  }
}

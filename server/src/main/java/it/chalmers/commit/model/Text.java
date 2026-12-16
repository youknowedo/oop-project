package it.chalmers.commit.model;

/** Validation of text values, shared by the classes in the model. */
final class Text {

  private Text() {}

  /**
   * Returns the value without surrounding whitespace, which is what the caller should store. A
   * missing or blank value is rejected, with {@code field} naming it in the message.
   */
  static String requireText(String value, String field) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    return value.strip();
  }
}

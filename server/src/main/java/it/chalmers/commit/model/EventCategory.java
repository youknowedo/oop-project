package it.chalmers.commit.model;

public enum EventCategory {
  SITTNING("sittning", "Sittning"),
  PUB_HANG("pub-hang", "Pub & häng"),
  STUDIELIV("studieliv", "Studieliv"),
  SPEL_HOBBY("spel-hobby", "Spel & hobby"),
  IDROTT_HALSA("idrott-halsa", "Idrott & hälsa"),
  OTHER("ovrigt", "Övrigt");

  private final String value;
  private final String label;

  EventCategory(String value, String label) {
    this.value = value;
    this.label = label;
  }

  public String value() {
    return value;
  }

  public String label() {
    return label;
  }

  public static EventCategory fromValue(String value) {
    for (EventCategory category : values()) {
      if (category.value.equals(value)) {
        return category;
      }
    }
    throw new IllegalArgumentException("Unknown event category: " + value);
  }
}

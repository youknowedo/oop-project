package it.chalmers.commit.model;

/**
 * Which part of a list of events to return, and in what order. A null limit returns everything from
 * the offset. With listedOnly, drafts, cancelled and finished events are left out. With
 * hideFinished, only the finished ones are, so an organizer still sees drafts and cancelled events.
 */
public record EventPage(
    Sort sort, int offset, Integer limit, boolean listedOnly, boolean hideFinished) {

  private static final int MAX_LIMIT = 100;

  /** The orders a list can have. Events that are equal in one of them are listed soonest first. */
  public enum Sort {
    START_ASC("e.date asc"),
    START_DESC("e.date desc"),
    NAME_ASC(Sort.NAME + " asc"),
    NAME_DESC(Sort.NAME + " desc"),
    PRICE_ASC("e.info.price asc nulls last"),
    PRICE_DESC("e.info.price desc nulls last");

    /** Swedish alphabetical order, ignoring case, whatever the database's default locale is. */
    private static final String NAME = "sql('lower(?) collate \"sv-SE-x-icu\"', e.name)";

    private final String order;

    Sort(String order) {
      this.order = order;
    }

    String order() {
      return order;
    }
  }

  public EventPage {
    if (offset < 0 || (limit != null && (limit < 1 || limit > MAX_LIMIT))) {
      throw new IllegalArgumentException("Invalid offset or limit");
    }
  }
}

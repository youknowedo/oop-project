package it.chalmers.commit.model;

/**
 * A ticket option as an organizer sends it when saving an event. An ID means one that already
 * exists, which is then renamed or repriced. Without an ID it is a new one.
 */
public record TicketOptionChange(Long id, String name, int price) {}

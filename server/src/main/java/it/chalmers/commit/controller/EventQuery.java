package it.chalmers.commit.controller;

import it.chalmers.commit.controller.http.Request;
import it.chalmers.commit.model.EventPage;
import it.chalmers.commit.model.EventSearch;
import java.util.Locale;

/** Reads how to search and page a list of events from the query parameters. */
final class EventQuery {

  private EventQuery() {}

  static EventSearch eventSearch(Request request) {
    return new EventSearch(
        request.queryParam("q").orElse(null),
        request.queryParam("category").orElse(null),
        request.queryParam("from").orElse(null),
        request.queryParam("to").orElse(null));
  }

  static EventPage eventPage(Request request) {
    return new EventPage(
        request
            .queryParam("sort")
            .filter(sort -> !sort.isBlank())
            .map(sort -> EventPage.Sort.valueOf(sort.toUpperCase(Locale.ROOT).replace('-', '_')))
            .orElse(EventPage.Sort.START_ASC),
        request.queryParam("offset").map(Integer::parseInt).orElse(0),
        request.queryParam("limit").map(Integer::valueOf).orElse(null),
        request.queryParam("listed").map(Boolean::parseBoolean).orElse(false),
        request.queryParam("hideFinished").map(Boolean::parseBoolean).orElse(false));
  }
}

package it.chalmers.commit.controller.http;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

/**
 * An incoming request: the path parameters (like {@code {id}}), the query parameters (decoded), the
 * headers (names in lower case) and the raw body.
 */
public record Request(
    String method,
    Map<String, String> pathParams,
    Map<String, String> queryParams,
    Map<String, String> headers,
    String body) {

  public String header(String name) {
    return headers.get(name.toLowerCase());
  }

  /** The value of the cookie with this name, from the {@code Cookie} header. */
  public Optional<String> cookie(String name) {
    String cookies = header("Cookie");
    if (cookies == null) {
      return Optional.empty();
    }
    String prefix = name + "=";
    return Arrays.stream(cookies.split(";"))
        .map(String::strip)
        .filter(cookie -> cookie.startsWith(prefix))
        .map(cookie -> cookie.substring(prefix.length()))
        .findFirst();
  }

  public String pathParam(String name) {
    return pathParams.get(name);
  }

  /** The value of the query parameter with this name, if the URL has it. */
  public Optional<String> queryParam(String name) {
    return Optional.ofNullable(queryParams.get(name));
  }

  /** Parses the body as JSON, answering 400 if it is missing or invalid. */
  public <T> T body(Class<T> type) {
    try {
      return Json.fromJson(body, type);
    } catch (IllegalArgumentException e) {
      throw HttpException.badRequest(e.getMessage());
    }
  }
}

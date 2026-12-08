package it.chalmers.commit.controller.http;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;

/**
 * An incoming request: the path parameters (like {@code {id}}), the headers (names in lower case),
 * the raw body and the raw query string.
 */
public record Request(
    String method,
    Map<String, String> pathParams,
    Map<String, String> headers,
    String body,
    String rawQuery) {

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

  /** The first decoded value of a query parameter, or null if absent. */
  public String queryParam(String name) {
    if (rawQuery == null) {
      return null;
    }
    for (String part : rawQuery.split("&")) {
      String[] pair = part.split("=", 2);
      if (URLDecoder.decode(pair[0], StandardCharsets.UTF_8).equals(name)) {
        return pair.length == 2 ? URLDecoder.decode(pair[1], StandardCharsets.UTF_8) : "";
      }
    }
    return null;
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

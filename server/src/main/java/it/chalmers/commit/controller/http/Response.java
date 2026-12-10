package it.chalmers.commit.controller.http;

import java.util.ArrayList;
import java.util.List;

/**
 * What a handler answers with: a status code, a body and any extra headers. A {@code byte[]} body
 * is sent as it is, any other object as JSON, and {@code null} means no body.
 */
public record Response(int status, Object body, List<Header> headers) {

  /** One response header. The same name can occur more than once, as with {@code Set-Cookie}. */
  public record Header(String name, String value) {}

  public Response(int status, Object body) {
    this(status, body, List.of());
  }

  public static Response ok(Object body) {
    return new Response(200, body);
  }

  public static Response created(Object body) {
    return new Response(201, body);
  }

  /** A file, sent as it is. */
  public static Response file(String contentType, byte[] content) {
    return new Response(200, content).withHeader("Content-Type", contentType);
  }

  public static Response noContent() {
    return new Response(204, null);
  }

  /** Sends the browser on to another address, without a body. */
  public static Response redirect(String location) {
    return new Response(302, null).withHeader("Location", location);
  }

  /** A copy of this response with one more header. */
  public Response withHeader(String name, String value) {
    List<Header> added = new ArrayList<>(headers);
    added.add(new Header(name, value));
    return new Response(status, body, List.copyOf(added));
  }
}

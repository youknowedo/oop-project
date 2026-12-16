package it.chalmers.commit.controller.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import it.chalmers.commit.view.ErrorView;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sends each request to the handler registered for its method and path. Paths can contain
 * parameters, like {@code /api/events/{id}}. Also adds the CORS headers, answers preflight requests
 * and turns exceptions into JSON error responses.
 */
public class Router implements HttpHandler {

  // Larger than any file a handler accepts, so the handler can explain its own limit.
  private static final int MAX_BODY_BYTES = 3 * 1024 * 1024;

  private record Route(String method, List<String> segments, Handler handler) {}

  private final String allowedOrigin;
  private final List<Route> routes = new ArrayList<>();

  public Router(String allowedOrigin) {
    this.allowedOrigin = allowedOrigin;
  }

  public void get(String path, Handler handler) {
    add("GET", path, handler);
  }

  public void post(String path, Handler handler) {
    add("POST", path, handler);
  }

  public void put(String path, Handler handler) {
    add("PUT", path, handler);
  }

  public void delete(String path, Handler handler) {
    add("DELETE", path, handler);
  }

  private void add(String method, String path, Handler handler) {
    routes.add(new Route(method, split(path), handler));
  }

  @Override
  public void handle(HttpExchange exchange) throws IOException {
    exchange.getResponseHeaders().add("Access-Control-Allow-Origin", allowedOrigin);
    // Lets the web app send the session cookie when it runs on another port, as in development.
    exchange.getResponseHeaders().add("Access-Control-Allow-Credentials", "true");
    exchange.getResponseHeaders().add("Vary", "Origin");

    try (exchange) {
      if (exchange.getRequestMethod().equals("OPTIONS")) {
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");
        exchange.sendResponseHeaders(204, -1);
        return;
      }
      send(exchange, respond(exchange));
    }
  }

  private Response respond(HttpExchange exchange) throws IOException {
    String method = exchange.getRequestMethod();
    List<String> path = split(exchange.getRequestURI().getPath());
    boolean pathExists = false;

    for (Route route : routes) {
      Optional<Map<String, String>> params = match(route.segments(), path);
      if (params.isEmpty()) {
        continue;
      }
      pathExists = true;
      if (!route.method().equals(method)) {
        continue;
      }
      byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
      if (body.length > MAX_BODY_BYTES) {
        return error(413, "The request is too large");
      }
      try {
        Request request =
            new Request(
                method,
                params.get(),
                query(exchange.getRequestURI().getRawQuery()),
                headers(exchange),
                body);
        return route.handler().handle(request);
      } catch (HttpException e) {
        return error(e.status(), e.getMessage());
      } catch (IllegalArgumentException e) {
        // The model rejects bad input this way, for example a blank name. A NullPointerException
        // is a bug and ends up as a 500 below, so handlers check for missing fields themselves.
        return error(400, e.getMessage());
      } catch (IllegalStateException e) {
        // The model rejects changes that are not allowed right now, for example signing up late.
        return error(409, e.getMessage());
      } catch (Exception e) {
        e.printStackTrace();
        return error(500, "Internal server error");
      }
    }
    return pathExists ? error(405, "Method not allowed") : error(404, "Not found");
  }

  private static Map<String, String> headers(HttpExchange exchange) {
    Map<String, String> headers = new HashMap<>();
    exchange
        .getRequestHeaders()
        .forEach((name, values) -> headers.put(name.toLowerCase(), values.get(0)));
    return headers;
  }

  /** The query parameters, decoded. If a name occurs more than once, the first value is used. */
  private static Map<String, String> query(String rawQuery) {
    Map<String, String> params = new HashMap<>();
    if (rawQuery == null || rawQuery.isEmpty()) {
      return params;
    }
    for (String pair : rawQuery.split("&")) {
      int equals = pair.indexOf('=');
      String name = equals < 0 ? pair : pair.substring(0, equals);
      String value = equals < 0 ? "" : pair.substring(equals + 1);
      params.putIfAbsent(decode(name), decode(value));
    }
    return params;
  }

  private static String decode(String part) {
    return URLDecoder.decode(part, StandardCharsets.UTF_8);
  }

  private static Response error(int status, String message) {
    return new Response(status, new ErrorView(message));
  }

  private static void send(HttpExchange exchange, Response response) throws IOException {
    response
        .headers()
        .forEach(header -> exchange.getResponseHeaders().add(header.name(), header.value()));
    if (response.body() == null) {
      exchange.sendResponseHeaders(response.status(), -1);
      return;
    }
    byte[] bytes;
    if (response.body() instanceof byte[] file) {
      bytes = file;
    } else {
      bytes = Json.toJson(response.body()).getBytes(StandardCharsets.UTF_8);
      exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
    }
    exchange.sendResponseHeaders(response.status(), bytes.length);
    try (OutputStream out = exchange.getResponseBody()) {
      out.write(bytes);
    }
  }

  private static List<String> split(String path) {
    return Arrays.stream(path.split("/")).filter(part -> !part.isEmpty()).toList();
  }

  private static Optional<Map<String, String>> match(List<String> pattern, List<String> path) {
    if (pattern.size() != path.size()) {
      return Optional.empty();
    }
    Map<String, String> params = new HashMap<>();
    for (int i = 0; i < pattern.size(); i++) {
      String expected = pattern.get(i);
      if (expected.startsWith("{") && expected.endsWith("}")) {
        params.put(expected.substring(1, expected.length() - 1), path.get(i));
      } else if (!expected.equals(path.get(i))) {
        return Optional.empty();
      }
    }
    return Optional.of(params);
  }
}

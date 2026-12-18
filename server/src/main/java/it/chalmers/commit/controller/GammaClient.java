package it.chalmers.commit.controller;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.chalmers.commit.model.Authority;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Talks to Gamma, the IT section's account system, as an OAuth 2.0 client using the authorization
 * code flow with PKCE. The endpoints are the ones Gamma lists at {@code
 * /.well-known/openid-configuration}.
 *
 * <p>Gamma does not put groups in its OAuth tokens or user info. They come from Gamma's client API,
 * which takes the client's API key instead of the user's token.
 */
public class GammaClient {

  /**
   * How to reach Gamma. The client ID and secret come from the client registered in Gamma, and the
   * redirect URI must be exactly one of the redirect URIs registered for it. The API key is {@code
   * <id>:<token>}, and is only needed to look up groups.
   */
  public record Config(
      String baseUrl,
      String clientId,
      String clientSecret,
      String redirectUri,
      Optional<String> apiKey) {}

  /**
   * Who logged in. {@code id} is Gamma's stable user ID ({@code sub}), not the Chalmers ID. {@code
   * cid}, {@code email} and {@code pictureUrl} are null if Gamma sent no Chalmers ID, email or
   * picture URL.
   */
  public record GammaUser(
      String id, String name, String nick, String cid, String email, String pictureUrl) {}

  /** A group the user is in, such as a committee, and their post there. */
  public record Group(String name, String superGroup, String post) {}

  private static final String SCOPES = "openid profile email";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  private final Config config;
  private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

  public GammaClient(Config config) {
    this.config = config;
  }

  /** The address to send the browser to, so the user can log in at Gamma. */
  public String authorizeUrl(String state, String codeChallenge) {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("response_type", "code");
    params.put("client_id", config.clientId());
    params.put("redirect_uri", config.redirectUri());
    params.put("scope", SCOPES);
    params.put("state", state);
    params.put("code_challenge", codeChallenge);
    params.put("code_challenge_method", "S256");
    return config.baseUrl() + "/oauth2/authorize?" + form(params);
  }

  /**
   * Exchanges the code Gamma sent back for an access token, and asks Gamma who it belongs to.
   * Throws {@link IOException} if Gamma refuses or cannot be reached.
   */
  public GammaUser fetchUser(String code, String codeVerifier)
      throws IOException, InterruptedException {
    Map<String, String> params = new LinkedHashMap<>();
    params.put("grant_type", "authorization_code");
    params.put("code", code);
    params.put("redirect_uri", config.redirectUri());
    params.put("code_verifier", codeVerifier);
    HttpRequest tokenRequest =
        HttpRequest.newBuilder(URI.create(config.baseUrl() + "/oauth2/token"))
            .timeout(TIMEOUT)
            .header("Authorization", basicAuth())
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(form(params)))
            .build();
    String accessToken = string(send(tokenRequest), "access_token");

    HttpRequest userInfoRequest =
        HttpRequest.newBuilder(URI.create(config.baseUrl() + "/oauth2/userinfo"))
            .timeout(TIMEOUT)
            .header("Authorization", "Bearer " + accessToken)
            .header("Accept", "application/json")
            .GET()
            .build();
    JsonObject info = send(userInfoRequest);
    return new GammaUser(
        string(info, "sub"),
        fullName(info),
        nick(info),
        optionalString(info, "cid"),
        optionalString(info, "email"),
        optionalString(info, "picture"));
  }

  /**
   * The groups the user is in. Empty if there is no API key, or if Gamma does not know the user as
   * one who has approved this client. Throws {@link IOException} if Gamma refuses or cannot be
   * reached.
   *
   * <p>Gamma answers 404 both for unknown users and for users who have not approved the client.
   */
  public List<Group> fetchGroups(UUID userId) throws IOException, InterruptedException {
    if (config.apiKey().isEmpty()) {
      return List.of();
    }
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(config.baseUrl() + "/api/client/v1/groups/for/" + userId))
            .timeout(TIMEOUT)
            .header("Authorization", "pre-shared " + config.apiKey().get())
            .header("Accept", "application/json")
            .GET()
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() == 404) {
      return List.of();
    }
    List<Group> groups = new ArrayList<>();
    for (JsonElement element : JsonParser.parseString(body(request, response)).getAsJsonArray()) {
      JsonObject group = element.getAsJsonObject();
      groups.add(
          new Group(
              string(group, "prettyName"),
              string(group.getAsJsonObject("superGroup"), "prettyName"),
              string(group.getAsJsonObject("post"), "svName")));
    }
    return groups;
  }

  /**
   * The authorities the user has on our client in Gamma, leaving out any we don't know. Empty
   * optional if there is no API key to ask with, and an empty set if Gamma does not know the user
   * as one who has approved this client. Throws {@link IOException} if Gamma refuses or cannot be
   * reached.
   */
  public Optional<Set<Authority>> fetchAuthorities(UUID userId)
      throws IOException, InterruptedException {
    if (config.apiKey().isEmpty()) {
      return Optional.empty();
    }
    HttpRequest request =
        HttpRequest.newBuilder(
                URI.create(config.baseUrl() + "/api/client/v1/authorities/for/" + userId))
            .timeout(TIMEOUT)
            .header("Authorization", "pre-shared " + config.apiKey().get())
            .header("Accept", "application/json")
            .GET()
            .build();
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() == 404) {
      return Optional.of(Set.of());
    }
    Set<Authority> authorities = EnumSet.noneOf(Authority.class);
    for (JsonElement element : JsonParser.parseString(body(request, response)).getAsJsonArray()) {
      switch (element.getAsString()) {
        case "admin" -> authorities.add(Authority.ADMIN);
        case "organizer" -> authorities.add(Authority.ORGANIZER);
        default -> {}
      }
    }
    return Optional.of(authorities);
  }

  /**
   * The names the groups organize events as: the super group, such as {@code digIT}, since a group
   * itself is one year's members of it.
   */
  public static List<String> organizerNames(List<Group> groups) {
    return groups.stream().map(Group::superGroup).distinct().toList();
  }

  /**
   * The first and last name. Gamma's {@code name} claim also holds the nickname ({@code First
   * 'nick' Last}), so it is only used if both parts are missing.
   */
  private static String fullName(JsonObject info) {
    String given = Objects.requireNonNullElse(optionalString(info, "given_name"), "");
    String family = Objects.requireNonNullElse(optionalString(info, "family_name"), "");
    String full = (given + " " + family).strip();
    return full.isEmpty() ? firstClaim(info, "name", "nickname", "cid") : full;
  }

  private static String nick(JsonObject info) {
    return firstClaim(info, "nickname", "cid", "name");
  }

  /** The first of the claims that has a value. */
  private static String firstClaim(JsonObject info, String... claims) {
    for (String claim : claims) {
      String value = optionalString(info, claim);
      if (value != null && !value.isBlank()) {
        return value;
      }
    }
    return "Gamma user";
  }

  private JsonObject send(HttpRequest request) throws IOException, InterruptedException {
    HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
    return JsonParser.parseString(body(request, response)).getAsJsonObject();
  }

  /** The body may name the reason, such as an expired code. It holds no secrets of ours. */
  private static String body(HttpRequest request, HttpResponse<String> response)
      throws IOException {
    if (response.statusCode() != 200) {
      throw new IOException(
          "Gamma answered "
              + response.statusCode()
              + " to "
              + request.uri().getPath()
              + ": "
              + response.body());
    }
    return response.body();
  }

  /** RFC 6749 section 2.3.1: both parts are form-encoded before they are joined. */
  private String basicAuth() {
    String credentials = encode(config.clientId()) + ":" + encode(config.clientSecret());
    return "Basic "
        + Base64.getEncoder().encodeToString(credentials.getBytes(StandardCharsets.UTF_8));
  }

  private static String string(JsonObject json, String name) throws IOException {
    String value = optionalString(json, name);
    if (value == null) {
      throw new IOException("Gamma's answer has no " + name);
    }
    return value;
  }

  private static String optionalString(JsonObject json, String name) {
    return json.has(name) && json.get(name).isJsonPrimitive() ? json.get(name).getAsString() : null;
  }

  private static String form(Map<String, String> params) {
    return params.entrySet().stream()
        .map(param -> encode(param.getKey()) + "=" + encode(param.getValue()))
        .collect(Collectors.joining("&"));
  }

  private static String encode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}

package it.chalmers.commit.controller;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Talks to Gamma, the IT section's account system, as an OAuth 2.0 client using the authorization
 * code flow with PKCE. The endpoints are the ones Gamma lists at {@code
 * /.well-known/openid-configuration}.
 */
public class GammaClient {

  /**
   * How to reach Gamma. The client ID and secret come from the client registered in Gamma, and the
   * redirect URI must be exactly one of the redirect URIs registered for it.
   */
  public record Config(String baseUrl, String clientId, String clientSecret, String redirectUri) {}

  /**
   * Who logged in. {@code id} is Gamma's stable user ID ({@code sub}), not the Chalmers ID. {@code
   * email} and {@code pictureUrl} are null if Gamma sent no email or picture URL.
   */
  public record GammaUser(String id, String name, String nick, String email, String pictureUrl) {}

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
        optionalString(info, "email"),
        optionalString(info, "picture"));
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
    if (response.statusCode() != 200) {
      // The body may name the reason, such as an expired code. It holds no secrets of ours.
      throw new IOException(
          "Gamma answered "
              + response.statusCode()
              + " to "
              + request.uri().getPath()
              + ": "
              + response.body());
    }
    return JsonParser.parseString(response.body()).getAsJsonObject();
  }

  private String basicAuth() {
    // RFC 6749 section 2.3.1: both parts are form-encoded before they are joined.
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

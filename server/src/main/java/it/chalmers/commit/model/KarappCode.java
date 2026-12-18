package it.chalmers.commit.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

/**
 * The contents of the personal QR code in the Chalmers Studentkår app: a JWT with the holder's
 * Chalmers ID ({@code cid}) and an expiry time ({@code exp}, in seconds) about a minute ahead.
 *
 * <p>The signature is HS256, made with a secret only the kår has, so it cannot be checked here and
 * anyone can make a code with any contents. A code therefore only says who someone claims to be.
 * Whether they get in is decided by the event's own sign-ups, see {@link Event#checkIn}. The name
 * and membership status in the code are not read.
 */
public record KarappCode(String cid, Instant expiresAt) {

  /** Room for the server's clock and the kår's to differ a little. */
  private static final Duration LEEWAY = Duration.ofSeconds(10);

  /** Reads the text of a scanned QR code, or empty if it is not a kårapp code. */
  public static Optional<KarappCode> parse(String text) {
    if (text == null) {
      return Optional.empty();
    }
    String[] parts = text.strip().split("\\.", -1);
    if (parts.length != 3) {
      return Optional.empty();
    }
    try {
      String json = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
      JsonElement payload = JsonParser.parseString(json);
      if (!payload.isJsonObject()) {
        return Optional.empty();
      }
      JsonObject claims = payload.getAsJsonObject();
      JsonElement cid = claims.get("cid");
      JsonElement exp = claims.get("exp");
      if (cid == null
          || !cid.isJsonPrimitive()
          || cid.getAsString().isBlank()
          || exp == null
          || !exp.isJsonPrimitive()
          || !exp.getAsJsonPrimitive().isNumber()) {
        return Optional.empty();
      }
      return Optional.of(new KarappCode(cid.getAsString(), Instant.ofEpochSecond(exp.getAsLong())));
    } catch (IllegalArgumentException | JsonParseException e) {
      return Optional.empty();
    }
  }

  public boolean isExpiredAt(Instant now) {
    return now.isAfter(expiresAt.plus(LEEWAY));
  }
}

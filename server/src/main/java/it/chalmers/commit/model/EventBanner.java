package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.Arrays;
import java.util.UUID;
import org.hibernate.Length;

/**
 * An event's banner image. It is a table of its own, so listing events does not read any images. A
 * new image gets a new ID, so an ID always stands for the same bytes.
 */
@Entity
@Table(name = "event_banners")
public class EventBanner {

  public static final int MAX_BYTES = 2 * 1024 * 1024;

  @Id private String id;

  @Column(name = "content_type", nullable = false)
  private String contentType;

  @Column(nullable = false, length = Length.LONG32)
  private byte[] data;

  /** For Hibernate, which fills in the fields itself. */
  protected EventBanner() {}

  /** The type is read from the bytes, so a file cannot claim to be something it is not. */
  public EventBanner(byte[] data) {
    if (data.length > MAX_BYTES) {
      throw new IllegalArgumentException("A banner can be at most 2 MB");
    }
    this.id = UUID.randomUUID().toString();
    this.contentType = typeOf(data);
    this.data = data.clone();
  }

  private static String typeOf(byte[] data) {
    if (matches(data, 0, 0xFF, 0xD8, 0xFF)) {
      return "image/jpeg";
    }
    if (matches(data, 0, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n')) {
      return "image/png";
    }
    if (matches(data, 0, 'R', 'I', 'F', 'F') && matches(data, 8, 'W', 'E', 'B', 'P')) {
      return "image/webp";
    }
    throw new IllegalArgumentException("A banner must be a JPEG, PNG or WebP image");
  }

  private static boolean matches(byte[] data, int offset, int... signature) {
    byte[] expected = new byte[signature.length];
    for (int i = 0; i < signature.length; i++) {
      expected[i] = (byte) signature[i];
    }
    return data.length >= offset + expected.length
        && Arrays.equals(data, offset, offset + expected.length, expected, 0, expected.length);
  }

  public String getId() {
    return id;
  }

  public String getContentType() {
    return contentType;
  }

  public byte[] getData() {
    return data.clone();
  }
}

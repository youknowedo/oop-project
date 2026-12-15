package it.chalmers.commit.model;

/**
 * The privacy notice the web app shows. Raise {@link #VERSION} when its text changes in a way that
 * users must read again: everyone who accepted an older version is then asked at their next visit.
 */
public final class PrivacyNotice {

  public static final int VERSION = 1;

  private PrivacyNotice() {}
}

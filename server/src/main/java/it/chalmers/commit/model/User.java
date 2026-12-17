package it.chalmers.commit.model;

import static it.chalmers.commit.model.Text.requireText;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.hibernate.Length;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/** A person using the app. Two instances with the same ID are the same user. */
@Entity
@Table(name = "users")
public class User {
  @Id private String id;

  @Column(nullable = false, length = Length.LONG32)
  private String name;

  @Column(nullable = false, length = Length.LONG32)
  private String nick;

  /**
   * Null for users without one: the dev users, and Gamma users who have not logged in since the
   * column was added.
   */
  @Column(length = Length.LONG32)
  private String email;

  /**
   * The Chalmers ID, which the kårapp's QR code holds, so it is how a scanned code finds its
   * sign-up. Null for users without one: the dev users, and Gamma users who have not logged in
   * since the column was added.
   */
  @Column(length = Length.LONG32)
  private String cid;

  /**
   * The user's authorities in Gamma, as of the last time they were fetched. Loaded like the food
   * preferences.
   */
  @ElementCollection(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @CollectionTable(
      name = "user_authorities",
      joinColumns = @JoinColumn(name = "user_id"),
      foreignKey = @ForeignKey(name = "user_authorities_user_id_fkey"))
  @OrderBy
  @Enumerated(EnumType.STRING)
  @Column(name = "authority", nullable = false)
  private Set<Authority> authorities = new LinkedHashSet<>();

  /**
   * Loaded together with the user, so it can still be read after the transaction has ended. It uses
   * a query of its own, which Users.update relies on to read the list after locking the user. When
   * many users are loaded at once, such as everyone signed up for an event, they share that query.
   * Ordered by the preference text, so the list is always in the same order.
   */
  @ElementCollection(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @CollectionTable(
      name = "user_food_preferences",
      joinColumns = @JoinColumn(name = "user_id"),
      foreignKey = @ForeignKey(name = "user_food_preferences_user_id_fkey"))
  @OrderBy
  @Column(name = "food_preference", nullable = false, length = Length.LONG32)
  private Set<String> foodPreferences;

  /**
   * The names of the user's groups in Gamma, as of the last time they were fetched. Being in any
   * group lets the user organize events. Loaded like the food preferences.
   */
  @ElementCollection(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @CollectionTable(
      name = "user_groups",
      joinColumns = @JoinColumn(name = "user_id"),
      foreignKey = @ForeignKey(name = "user_groups_user_id_fkey"))
  @OrderBy
  @Column(name = "group_name", nullable = false, length = Length.LONG32)
  private Set<String> groups = new LinkedHashSet<>();

  /** Null if there is no picture, as for the dev users. */
  @Column(name = "picture_url", length = Length.LONG32)
  private String pictureUrl;

  /** When the user accepted the privacy notice, and which version. Both null until they have. */
  @Column(name = "consented_at")
  private Instant consentedAt;

  @Column(name = "notice_version")
  private Integer noticeVersion;

  /**
   * When the user agreed to their food preferences being saved. Null if they have not, and then
   * there are no preferences.
   */
  @Column(name = "food_consented_at")
  private Instant foodConsentedAt;

  /** Whether other users see the nick in the participant lists of events this user attends. */
  @Column(name = "show_in_participant_lists", nullable = false)
  private boolean shownInParticipantLists = true;

  /** For Hibernate, which fills in the fields itself. */
  protected User() {}

  public User(
      String id, String name, String nick, UserRole role, Collection<String> foodPreferences) {
    this.id = id;
    this.name = name;
    this.nick = nick;
    if (role == UserRole.ADMIN) {
      authorities.add(Authority.ADMIN);
    } else if (role == UserRole.ORGANIZER) {
      authorities.add(Authority.ORGANIZER);
    }
    this.foodPreferences = new LinkedHashSet<>(foodPreferences);
  }

  public void addFoodPreference(String foodPreference) {
    if (foodConsentedAt == null) {
      throw new IllegalArgumentException("Food preferences need the user's consent");
    }
    foodPreferences.add(Objects.requireNonNull(foodPreference, "Food preference is required"));
  }

  public void removeFoodPreference(String foodPreference) {
    foodPreferences.remove(foodPreference);
  }

  public Set<String> getFoodPreferences() {
    return foodPreferences;
  }

  public String getName() {
    return this.name;
  }

  public String getNick() {
    return this.nick;
  }

  public String getId() {
    return this.id;
  }

  public Optional<String> getEmail() {
    return Optional.ofNullable(email);
  }

  /** Sets the email address. {@code null} or a blank one means the user has none. */
  public void updateEmail(String newEmail) {
    this.email = newEmail == null || newEmail.isBlank() ? null : newEmail.strip();
  }

  public Optional<String> getCid() {
    return Optional.ofNullable(cid);
  }

  /** Sets the Chalmers ID, in lower case. {@code null} or a blank one means the user has none. */
  public void updateCid(String newCid) {
    this.cid = newCid == null || newCid.isBlank() ? null : normalizeCid(newCid);
  }

  static String normalizeCid(String cid) {
    return cid.strip().toLowerCase(Locale.ROOT);
  }

  public UserRole getRole() {
    if (isAdmin()) {
      return UserRole.ADMIN;
    }
    return authorities.contains(Authority.ORGANIZER) ? UserRole.ORGANIZER : UserRole.STUDENT;
  }

  /** Replaces the user's authorities with the ones Gamma says they have now. */
  public void updateAuthorities(Collection<Authority> newAuthorities) {
    authorities.clear();
    authorities.addAll(newAuthorities);
  }

  /** Whether the user may create events and manage their own. */
  public boolean canOrganize() {
    return hasOrganizerRole() || !groups.isEmpty();
  }

  /**
   * Whether the user may put the name on an event as its organizer. Organizers and admins may write
   * anything, while someone who organizes through their groups has to pick one of them.
   */
  public boolean canOrganizeAs(String organizer) {
    return hasOrganizerRole() || groups.contains(organizer);
  }

  private boolean hasOrganizerRole() {
    return getRole() != UserRole.STUDENT;
  }

  public Set<String> getGroups() {
    return groups;
  }

  /** Replaces the user's groups with the ones Gamma says they are in now. */
  public void updateGroups(Collection<String> newGroups) {
    groups.clear();
    newGroups.stream().map(String::strip).filter(name -> !name.isEmpty()).forEach(groups::add);
  }

  public boolean isAdmin() {
    return authorities.contains(Authority.ADMIN);
  }

  /** Whether the user has accepted the current version of the privacy notice. */
  public boolean hasAcceptedNotice() {
    return noticeVersion != null && noticeVersion >= PrivacyNotice.VERSION;
  }

  /** When the user last accepted the privacy notice, or empty if they have not. */
  public Optional<Instant> getConsentedAt() {
    return Optional.ofNullable(consentedAt);
  }

  /** The version of the privacy notice the user last accepted, or empty if they have not. */
  public Optional<Integer> getNoticeVersion() {
    return Optional.ofNullable(noticeVersion);
  }

  /** Records that the user has read and accepts the current version of the privacy notice. */
  public void acceptNotice(Instant now) {
    this.consentedAt = Objects.requireNonNull(now, "Time is required");
    this.noticeVersion = PrivacyNotice.VERSION;
  }

  public boolean isShownInParticipantLists() {
    return shownInParticipantLists;
  }

  /** Shows or hides the user's nick in the participant lists of the events they attend. */
  public void showInParticipantLists(boolean shown) {
    this.shownInParticipantLists = shown;
  }

  public boolean hasFoodConsent() {
    return foodConsentedAt != null;
  }

  /** Records that the user agrees to their food preferences being saved. */
  public void giveFoodConsent(Instant now) {
    if (foodConsentedAt == null) {
      this.foodConsentedAt = Objects.requireNonNull(now, "Time is required");
    }
  }

  /** Takes the food consent back, which also removes the saved preferences. */
  public void withdrawFoodConsent() {
    this.foodConsentedAt = null;
    foodPreferences.clear();
  }

  /** The address of the user's profile picture, or null if there is none. */
  public String getPictureUrl() {
    return this.pictureUrl;
  }

  public void updatePictureUrl(String newPictureUrl) {
    this.pictureUrl = newPictureUrl;
  }

  /** Sets the full name, without surrounding whitespace. A blank name is rejected. */
  public void updateName(String newName) {
    this.name = requireText(newName, "Name");
  }

  /** Sets the nickname, without surrounding whitespace. A blank nickname is rejected. */
  public void updateNick(String newNick) {
    this.nick = requireText(newNick, "Nick");
  }

  /** Uses the getter, because Hibernate may pass in a proxy whose own fields are empty. */
  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof User user && Objects.equals(id, user.getId());
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}

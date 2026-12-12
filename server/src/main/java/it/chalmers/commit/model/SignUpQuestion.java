package it.chalmers.commit.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Objects;
import org.hibernate.Length;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

/**
 * A question an organizer asks everyone who signs up for an event, and the rules for what counts as
 * a valid answer to it. The {@link Event} owns its questions and keeps them in order.
 */
@Entity
@Table(name = "signup_questions")
public class SignUpQuestion {

  public static final int MAX_PROMPT_LENGTH = 200;
  public static final int MAX_OPTION_LENGTH = 100;
  public static final int MAX_OPTIONS = 20;
  public static final int MAX_TEXT_ANSWER_LENGTH = 1000;
  public static final int MAX_SCRAMBLED_ANSWER_LENGTH = 100;
  public static final int SCALE_MIN = 1;
  public static final int SCALE_MAX = 5;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // Where the question is in the event's list. The event sets it.
  @Column(nullable = false)
  private int position;

  @Column(nullable = false, length = Length.LONG32)
  private String prompt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private QuestionType type;

  @Column(nullable = false)
  private boolean required;

  // Only choice questions have options. Loaded with the question, so it can be read after the
  // transaction has ended, and in a query of its own that is shared by all questions loaded at
  // once.
  @ElementCollection(fetch = FetchType.EAGER)
  @Fetch(FetchMode.SELECT)
  @BatchSize(size = 100)
  @CollectionTable(
      name = "signup_question_options",
      joinColumns = @JoinColumn(name = "question_id"),
      foreignKey = @ForeignKey(name = "signup_question_options_question_id_fkey"))
  @OrderColumn(name = "position")
  @Column(name = "label", nullable = false, length = Length.LONG32)
  private List<String> options;

  /** For Hibernate, which fills in the fields itself. */
  protected SignUpQuestion() {}

  public SignUpQuestion(String prompt, QuestionType type, boolean required, List<String> options) {
    Objects.requireNonNull(type, "Question type is required");
    this.prompt = requireText(prompt, "Question", MAX_PROMPT_LENGTH).strip();
    this.type = type;
    this.required = required;
    this.options = type.hasOptions() ? validOptions(options) : List.of();
  }

  private static List<String> validOptions(List<String> options) {
    List<String> cleaned =
        options == null
            ? List.of()
            : options.stream()
                .map(option -> requireText(option, "Option", MAX_OPTION_LENGTH).strip())
                .toList();
    if (cleaned.size() < 2 || cleaned.size() > MAX_OPTIONS) {
      throw new IllegalArgumentException(
          "A choice question needs between 2 and " + MAX_OPTIONS + " options");
    }
    if (cleaned.stream().distinct().count() != cleaned.size()) {
      throw new IllegalArgumentException("The options of a question must be different");
    }
    return List.copyOf(cleaned);
  }

  /**
   * Checks someone's answer, given as the chosen values. An empty answer is fine unless the
   * question is required. Throws {@link IllegalArgumentException} if the answer is not valid.
   */
  void requireValid(List<String> values) {
    if (values.isEmpty()) {
      if (required) {
        throw new IllegalArgumentException("Answer the question \"" + prompt + "\"");
      }
      return;
    }
    if (values.stream().anyMatch(value -> value == null || value.isBlank())) {
      throw new IllegalArgumentException("The answer to \"" + prompt + "\" must not be blank");
    }
    switch (type) {
      case TEXT -> {
        requireSingle(values);
        if (values.get(0).length() > MAX_TEXT_ANSWER_LENGTH) {
          throw new IllegalArgumentException("The answer to \"" + prompt + "\" is too long");
        }
      }
      case SCRAMBLED -> {
        requireSingle(values);
        if (values.get(0).length() > MAX_SCRAMBLED_ANSWER_LENGTH) {
          throw new IllegalArgumentException("The answer to \"" + prompt + "\" is too long");
        }
      }
      case SCALE -> {
        requireSingle(values);
        if (!isScaleValue(values.get(0))) {
          throw new IllegalArgumentException(
              "The answer to \"" + prompt + "\" must be " + SCALE_MIN + " to " + SCALE_MAX);
        }
      }
      case SINGLE_CHOICE -> {
        requireSingle(values);
        requireOptions(values);
      }
      case MULTIPLE_CHOICE -> {
        if (values.stream().distinct().count() != values.size()) {
          throw new IllegalArgumentException(
              "Each option of \"" + prompt + "\" can only be chosen once");
        }
        requireOptions(values);
      }
    }
  }

  private void requireSingle(List<String> values) {
    if (values.size() != 1) {
      throw new IllegalArgumentException("Give one answer to \"" + prompt + "\"");
    }
  }

  private void requireOptions(List<String> values) {
    if (!options.containsAll(values)) {
      throw new IllegalArgumentException(
          "The answer to \"" + prompt + "\" must be one of: " + String.join(", ", options));
    }
  }

  private static boolean isScaleValue(String value) {
    for (int allowed = SCALE_MIN; allowed <= SCALE_MAX; allowed++) {
      if (value.equals(String.valueOf(allowed))) {
        return true;
      }
    }
    return false;
  }

  /** Whether the other question asks the same thing in the same way. */
  boolean sameAs(SignUpQuestion other) {
    return prompt.equals(other.prompt)
        && type == other.type
        && required == other.required
        && options.equals(other.options);
  }

  void moveTo(int position) {
    this.position = position;
  }

  private static String requireText(String value, String field, int maxLength) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(field + " must not be blank");
    }
    if (value.strip().length() > maxLength) {
      throw new IllegalArgumentException(field + " can be at most " + maxLength + " characters");
    }
    return value;
  }

  public Long getId() {
    return id;
  }

  public String getPrompt() {
    return prompt;
  }

  public QuestionType getType() {
    return type;
  }

  public boolean isRequired() {
    return required;
  }

  public List<String> getOptions() {
    return List.copyOf(options);
  }
}

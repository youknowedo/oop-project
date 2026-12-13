package it.chalmers.commit.view;

import it.chalmers.commit.model.SignUpQuestion;
import java.util.List;

/**
 * A question people answer when they sign up. The type is {@code TEXT}, {@code SINGLE_CHOICE},
 * {@code MULTIPLE_CHOICE} or {@code SCALE} (1 to 5) or {@code SCRAMBLED}, and only the choice types
 * have options.
 */
public record QuestionView(
    long id, String prompt, String type, boolean required, List<String> options) {

  public static QuestionView of(SignUpQuestion question) {
    return new QuestionView(
        question.getId(),
        question.getPrompt(),
        question.getType().name(),
        question.isRequired(),
        question.getOptions());
  }
}

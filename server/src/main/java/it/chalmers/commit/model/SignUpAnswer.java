package it.chalmers.commit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import org.hibernate.Length;

/**
 * One value of someone's answer to a {@link SignUpQuestion}. A question that allows several values
 * (multiple choice) has one {@code SignUpAnswer} per chosen option.
 */
@Embeddable
public record SignUpAnswer(
    @Column(name = "question_id", nullable = false) Long questionId,
    @Column(nullable = false, length = Length.LONG32) String value) {}

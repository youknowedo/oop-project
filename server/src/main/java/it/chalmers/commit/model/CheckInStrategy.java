package it.chalmers.commit.model;

import java.time.LocalDateTime;
import java.util.Optional;

public interface CheckInStrategy {
  Optional<String> verify(User actor, String eventId, String submittedValue, LocalDateTime now);
}

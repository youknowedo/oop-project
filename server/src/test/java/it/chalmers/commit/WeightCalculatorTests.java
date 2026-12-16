package it.chalmers.commit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import it.chalmers.commit.model.RegistrationHistory;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.UserRole;
import it.chalmers.commit.model.WeightCalculator;
import java.util.List;
import org.junit.jupiter.api.Test;

public class WeightCalculatorTests {

  @Test
  void noHistoryShouldGiveZeroWeight() {
    User user = new User("user1", "Test User", "Test", UserRole.STUDENT, List.of());

    RegistrationHistory history = user1 -> List.of();
    WeightCalculator calculator = new WeightCalculator(history, java.time.LocalDateTime::now);
    assertEquals(0, calculator.weightOf(user));
  }
}

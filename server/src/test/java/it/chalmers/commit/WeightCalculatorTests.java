package it.chalmers.commit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import java.util.List;

import it.chalmers.commit.model.RegistrationHistory;
import it.chalmers.commit.model.User;
import it.chalmers.commit.model.UserRole;
import it.chalmers.commit.model.WeightCalculator;


public class WeightCalculatorTests {

    @Test 
    void noHistoryShouldGiveZeroWeight() {
        User user = new User("user1", "Test User", UserRole.STUDENT, List.of()); 
        
        RegistrationHistory history = user1 -> List.of();
        WeightCalculator calculator = new WeightCalculator(history);
        assertEquals(0, calculator.weightOf(user));
    }

}

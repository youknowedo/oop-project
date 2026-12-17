package it.chalmers.commit.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Orders queued registrations by arrival position plus the user's history penalty. */
public class Weighted implements AllocationStrategy {

  private record ScoredRegistration(Registration registration, int arrivalIndex, long score) {}

  private final WeightCalculator calculator;

  public Weighted(WeightCalculator calculator) {
    this.calculator = Objects.requireNonNull(calculator, "Weight calculator is required");
  }

  /** An order saved by an organizer comes first as it is. Weights only order the rest. */
  @Override
  public List<Registration> order(List<Registration> queue) {
    Map<String, Integer> weights = new HashMap<>();
    List<ScoredRegistration> scored = new ArrayList<>(queue.size());

    for (int arrivalIndex = 0; arrivalIndex < queue.size(); arrivalIndex++) {
      Registration registration = queue.get(arrivalIndex);
      String userId = registration.getUser().getId();
      int weight =
          weights.computeIfAbsent(userId, ignored -> calculator.weightOf(registration.getUser()));
      scored.add(new ScoredRegistration(registration, arrivalIndex, (long) arrivalIndex + weight));
    }

    return scored.stream()
        .sorted(
            Comparator.comparingInt((ScoredRegistration s) -> s.registration().queuePriority())
                .thenComparingLong(ScoredRegistration::score)
                .thenComparingInt(ScoredRegistration::arrivalIndex))
        .map(ScoredRegistration::registration)
        .toList();
  }
}

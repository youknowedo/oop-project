package it.chalmers.commit.model;

import java.util.Comparator;
import java.util.List;

/** Admits the saved queue first, then later sign-ups in order of arrival. */
public class FirstComeFirstServed implements AllocationStrategy {

  @Override
  public List<Registration> order(List<Registration> queue) {
    // The sort is stable, so guests without a saved priority keep their sign-up order.
    return queue.stream().sorted(Comparator.comparingInt(Registration::queuePriority)).toList();
  }
}

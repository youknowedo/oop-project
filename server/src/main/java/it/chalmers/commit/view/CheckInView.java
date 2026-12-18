package it.chalmers.commit.view;

import it.chalmers.commit.model.CheckIn;
import it.chalmers.commit.model.Event;

/**
 * The answer to a scanned code. {@code guest} is left out when the code did not lead to a sign-up,
 * and {@code checkedInAt} when the guest is not checked in.
 */
public record CheckInView(String outcome, RegistrationView guest, String checkedInAt) {

  public static CheckInView of(Event event, CheckIn checkIn) {
    return new CheckInView(
        checkIn.outcome().name(),
        checkIn.registration() == null ? null : RegistrationView.of(event, checkIn.registration()),
        checkIn.registration() == null || checkIn.registration().getCheckedInAt() == null
            ? null
            : checkIn.registration().getCheckedInAt().toString());
  }
}

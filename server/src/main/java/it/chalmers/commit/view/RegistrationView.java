package it.chalmers.commit.view;

import it.chalmers.commit.model.Registration;

/** One person's registration as the organizer sees it. */
public record RegistrationView(String userId, String userName) {

  public static RegistrationView of(Registration registration) {
    return new RegistrationView(registration.getUser().getId(), registration.getUser().getName());
  }
}

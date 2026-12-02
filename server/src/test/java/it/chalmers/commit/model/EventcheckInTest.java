package it.chalmers.commit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EventCheckInTest {

  private Event event;
  private User attendee;
  private Registration registration;
  private LocalDateTime start;

  @BeforeEach
  void setUp() {
    User organizer = new User("host-1", "Organizer", UserRole.ORGANIZER, List.of());
    attendee = new User("student-1", "Attendee", UserRole.STUDENT, List.of());
    start = LocalDateTime.now().plusDays(1);

    event =
        new Event(
            "event-1",
            organizer,
            "Test event",
            "Check-in test",
            start,
            start.plusHours(2),
            1,
            start);
    event.publishEvent();
    registration = event.signUp(attendee);
  }

  @Test
  void recordsArrivalForConfirmedAttendee() {
    CheckInStrategy strategy = (actor, eventId, value, now) -> Optional.of(attendee.getId());

    LocalDateTime result = event.checkIn(attendee, "test input", start, strategy);

    assertEquals(start, result);
    assertEquals(start, registration.getCheckedInAt());
    assertEquals(RegistrationStatus.ATTENDING, registration.getStatus());
  }

  @Test
  void rejectedVerificationLeavesRegistrationUnchecked() {
    CheckInStrategy strategy = (actor, eventId, value, now) -> Optional.empty();

    assertThrows(
        IllegalArgumentException.class,
        () -> event.checkIn(attendee, "test input", start, strategy));

    assertNull(registration.getCheckedInAt());
  }

  @Test
  void repeatedCheckInKeepsOriginalTimestamp() {
    CheckInStrategy strategy = (actor, eventId, value, now) -> Optional.of(attendee.getId());

    event.checkIn(attendee, "test input", start, strategy);
    LocalDateTime retry = event.checkIn(attendee, "test input", start.plusMinutes(5), strategy);

    assertEquals(start, retry);
    assertEquals(start, registration.getCheckedInAt());
  }

  @Test
  void queuedUserGetsRejected() {
    User attendee2 = new User("student-2", "Attendee", UserRole.STUDENT, List.of());
    Registration registration2 = event.signUp(attendee2);
    assertEquals(RegistrationStatus.QUEUED, registration2.getStatus());

    CheckInStrategy strategy = (actor, eventId, value, now) -> Optional.of(attendee2.getId());

    assertThrows(
        IllegalStateException.class, () -> event.checkIn(attendee2, "test input", start, strategy));
    assertNull(registration2.getCheckedInAt());
  }

  @Test
  void firstCheckInOutsideEventWindowIsRejected() {
    CheckInStrategy strategy = (actor, eventId, value, now) -> Optional.of(attendee.getId());

    assertThrows(
        IllegalStateException.class,
        () -> event.checkIn(attendee, "test input", start.minusMinutes(1), strategy));
    assertNull(registration.getCheckedInAt());

    assertThrows(
        IllegalStateException.class,
        () -> event.checkIn(attendee, "test input", event.getEndDate(), strategy));
    assertNull(registration.getCheckedInAt());
  }
}

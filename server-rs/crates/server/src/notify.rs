//! Where the routes tell users about what happened to their events.
//!
//! Nothing is sent yet: the functions only log who would be told. The notifications are added
//! here, in one place, so the routes need no change.

use domain::UserId;

/// Users who got a spot because the event's capacity was raised, or someone else gave one up.
pub fn admitted(event_name: &str, users: &[UserId]) {
    if !users.is_empty() {
        tracing::debug!(
            event = event_name,
            count = users.len(),
            "admitted: not sent yet"
        );
    }
}

/// Everyone with a spot or a place in the queue of a published event that was cancelled.
pub fn event_cancelled(event_name: &str, users: &[UserId]) {
    if !users.is_empty() {
        tracing::debug!(
            event = event_name,
            count = users.len(),
            "cancelled: not sent yet"
        );
    }
}

/// A user whose own sign-up was cancelled, by themselves.
pub fn signup_cancelled(event_name: &str, user: &UserId) {
    tracing::debug!(
        event = event_name,
        user = user.0,
        "sign-up cancelled: not sent yet"
    );
}

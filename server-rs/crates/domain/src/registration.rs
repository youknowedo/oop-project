//! Sign-ups and the queue.

use std::collections::{BTreeMap, HashMap};

use crate::{DateTime, QuestionId, TicketOptionId, UserId};

/// A registration's ID, given by the database.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct RegistrationId(pub i64);

/// Where a registration is.
///
/// ```text
/// (sign up) -> Queued    (event full)
/// (sign up) -> Attending (spot free)
/// Queued    -> Attending (promoted)
/// Queued    -> Cancelled (leaves the queue)
/// Attending -> Cancelled (cancels, or is removed)
/// Attending -> NoShow    (did not show up, set after the event)
/// ```
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum RegistrationStatus {
    Queued,
    Attending,
    Cancelled,
    NoShow,
}

/// Someone's answers to an event's questions: the chosen values by question, with a choice
/// question's values in the order of its options. Questions they did not answer are left out.
pub type Answers = BTreeMap<QuestionId, Vec<String>>;

/// One user's sign-up for one event. The attendees and the queue are both registrations, told
/// apart by their status. A cancelled one is kept, as history for the weighted queue.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Registration {
    /// `None` until it is saved.
    pub id: Option<RegistrationId>,
    pub user: UserId,
    pub status: RegistrationStatus,
    pub created_at: DateTime,
    pub cancelled_at: Option<DateTime>,
    /// The place an organizer gave it when saving the queue. Those with one come first.
    pub priority: Option<u32>,
    /// `None` when the event has no ticket options.
    pub ticket_option: Option<TicketOptionId>,
    /// Set by an organizer, who is the one who sees the payment come in.
    pub paid: bool,
    pub checked_in_at: Option<DateTime>,
    pub answers: Answers,
    /// How many places the user drops in a weighted queue, see [`weight`]. Not stored: the server
    /// works it out when it loads a weighted event's queue, and when someone signs up for one.
    pub weight: u32,
}

impl Registration {
    /// Whether it holds a spot or a place in the queue.
    #[must_use]
    pub fn is_active(&self) -> bool {
        matches!(
            self.status,
            RegistrationStatus::Queued | RegistrationStatus::Attending
        )
    }
}

/// What someone sends when signing up.
#[derive(Debug, Clone)]
pub struct SignUp {
    pub guest: UserId,
    /// Required when the event has ticket options, and refused when it has none.
    pub ticket_option: Option<TicketOptionId>,
    /// The chosen values by question.
    pub answers: HashMap<QuestionId, Vec<String>>,
    /// The guest's [`weight`], which only matters for a weighted event.
    pub weight: u32,
}

/// How one of a user's earlier registrations ended, for [`weight`].
#[derive(Debug, Clone, Copy)]
pub struct PastOutcome {
    pub status: RegistrationStatus,
    pub event_start: DateTime,
}

/// How many places a user drops in a weighted queue: the number of no-shows in a row, counting
/// back from their latest event that has started.
///
/// It works like a grid penalty in motorsport. A queued registration's score is its place in
/// order of arrival plus its user's weight, and the queue is sorted by score, ties going to the
/// earliest. So someone with one no-show in a row who signed up first still goes before someone
/// with a clean record who signed up third, but not before the second.
///
/// Attending resets the weight to 0, so users recover by showing up. Cancelling, late or not,
/// neither adds to nor ends the streak, since it frees the spot for someone else.
#[must_use]
pub fn weight(history: impl IntoIterator<Item = PastOutcome>, now: DateTime) -> u32 {
    let mut past: Vec<_> = history
        .into_iter()
        .filter(|outcome| outcome.event_start <= now)
        .collect();
    past.sort_by_key(|outcome| std::cmp::Reverse(outcome.event_start));
    let mut streak = 0;
    for outcome in past {
        match outcome.status {
            RegistrationStatus::NoShow => streak += 1,
            RegistrationStatus::Attending => break,
            RegistrationStatus::Queued | RegistrationStatus::Cancelled => {}
        }
    }
    streak
}

//! What the users are told, and when it is written down.
//!
//! A [`Notice`] is made by the route that changed something, and [`enqueue`]d in the transaction
//! that saves the change, so it is kept exactly when the change is. Mailing it is the job of
//! [`crate::worker`], which also keeps retrying if the mail server is down. This is the outbox
//! pattern: a request never talks to the mail server, so it neither waits for it nor can send a
//! mail about a change that was rolled back.

use domain::UserId;
use sqlx::PgConnection;

use crate::db::outbox;

/// A message to some users, as the outbox keeps it. The wording is the Java server's.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Notice {
    kind: &'static str,
    recipients: Vec<UserId>,
    subject: String,
    body: String,
}

impl Notice {
    /// Users who got a spot because the event's capacity was raised, or someone else gave one up,
    /// or because they signed up while there was one.
    #[must_use]
    pub fn admitted(event_name: &str, users: &[UserId]) -> Self {
        Self {
            kind: "EVENT_ADMITTED",
            recipients: users.to_vec(),
            subject: "You're in!".into(),
            body: format!("Your spot at {event_name} is confirmed."),
        }
    }

    /// A user whose own sign-up was cancelled, by themselves.
    #[must_use]
    pub fn signup_cancelled(event_name: &str, user: &UserId) -> Self {
        Self {
            kind: "SIGNUP_CANCELLED",
            recipients: vec![user.clone()],
            subject: "Din anmälan har avbokats".into(),
            body: format!("Din anmälan till {event_name} har avbokats."),
        }
    }

    /// Everyone with a spot or a place in the queue of a published event that was cancelled.
    #[must_use]
    pub fn event_cancelled(event_name: &str, users: &[UserId]) -> Self {
        Self {
            kind: "EVENT_CANCELLED",
            recipients: users.to_vec(),
            subject: format!("{event_name} är inställt"),
            body: format!("Eventet {event_name} har ställts in."),
        }
    }

    /// The users who asked to be told when sign-up for the event opens.
    #[must_use]
    pub fn new_tickets(event_name: &str, users: &[UserId]) -> Self {
        Self {
            kind: "NEW_TICKETS",
            recipients: users.to_vec(),
            subject: format!("Öppen anmälan för {event_name}"),
            body: format!("Nu kan du anmäla dig till {event_name}!"),
        }
    }
}

/// Writes the notices to the outbox, on the connection of the transaction that holds the change
/// they report. Notices without recipients are skipped.
pub async fn enqueue(conn: &mut PgConnection, notices: &[Notice]) -> sqlx::Result<()> {
    for notice in notices {
        if notice.recipients.is_empty() {
            continue;
        }
        let recipients: Vec<&str> = notice
            .recipients
            .iter()
            .map(|user| user.0.as_str())
            .collect();
        outbox::enqueue(
            conn,
            notice.kind,
            &recipients,
            &notice.subject,
            &notice.body,
        )
        .await?;
    }
    Ok(())
}

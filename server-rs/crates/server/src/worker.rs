//! The background task that does what happens without a request: mailing the outbox, announcing
//! opened sign-ups and tidying up.

use std::time::Duration;

use sqlx::PgPool;
use tokio::sync::watch;
use tokio::time::{MissedTickBehavior, interval};

use crate::clock;
use crate::db::{events, outbox, subscriptions};
use crate::mail::Mailer;
use crate::notify::{self, Notice};

/// How often the outbox is looked through.
const SEND_EVERY: Duration = Duration::from_secs(5);

/// How often sign-ups that opened are announced and old notifications are removed.
const HOUSEKEEPING_EVERY: Duration = Duration::from_secs(60);

/// How many notifications are claimed at a time.
const BATCH: i64 = 20;

/// What the worker needs to know besides the database.
pub struct Worker {
    pub pool: PgPool,
    /// `None` when `SMTP_HOST` is not set: the notifications are dropped instead of mailed.
    pub mailer: Option<Mailer>,
    /// With dev login on, the address that mails to the dev user `student` go to, since that user
    /// has none.
    pub dev_student_email: Option<String>,
}

impl Worker {
    /// Runs until `shutdown` changes, finishing the batch it is on. It never gives up on an
    /// error: it logs it and tries again at the next tick.
    pub async fn run(self, mut shutdown: watch::Receiver<bool>) {
        let mut send = interval(SEND_EVERY);
        let mut housekeeping = interval(HOUSEKEEPING_EVERY);
        send.set_missed_tick_behavior(MissedTickBehavior::Delay);
        housekeeping.set_missed_tick_behavior(MissedTickBehavior::Delay);
        loop {
            tokio::select! {
                _ = housekeeping.tick() => self.housekeeping().await,
                _ = send.tick() => self.send_due().await,
                _ = shutdown.changed() => break,
            }
        }
        tracing::info!("The notification worker stopped");
    }

    async fn housekeeping(&self) {
        if let Err(error) = announce_opened_signups(&self.pool).await {
            tracing::error!(%error, "Could not announce opened sign-ups");
        }
        match outbox::delete_old(&self.pool).await {
            Ok(0) => {}
            Ok(count) => tracing::debug!(count, "Removed old notifications"),
            Err(error) => tracing::error!(%error, "Could not remove old notifications"),
        }
    }

    /// Mails the notifications that are due, as many batches as there are.
    async fn send_due(&self) {
        let Some(mailer) = &self.mailer else {
            match outbox::discard_unsent(&self.pool).await {
                Ok(0) => {}
                Ok(count) => tracing::debug!(count, "Mail is off: dropped notifications"),
                Err(error) => tracing::error!(%error, "Could not drop notifications"),
            }
            return;
        };
        loop {
            let due = match outbox::claim_due(&self.pool, BATCH).await {
                Ok(due) => due,
                Err(error) => {
                    tracing::error!(%error, "Could not read the outbox");
                    return;
                }
            };
            let full = due.len() == usize::try_from(BATCH).unwrap_or(usize::MAX);
            for notification in due {
                if let Err(error) = self.send_one(mailer, notification).await {
                    tracing::error!(%error, "Could not record how a notification went");
                    return;
                }
            }
            if !full {
                return;
            }
        }
    }

    /// Mails one notification and records the outcome. A failure to send is recorded, one to
    /// record is returned.
    async fn send_one(&self, mailer: &Mailer, due: outbox::Due) -> sqlx::Result<()> {
        let address = match (&self.dev_student_email, due.user_id.as_str()) {
            (Some(address), "student") => Some(address.clone()),
            _ => due.email.clone(),
        };
        let Some(address) = address else {
            return outbox::delete(&self.pool, due.id).await;
        };
        match mailer.send(&address, &due.subject, &due.body).await {
            Ok(()) => outbox::mark_sent(&self.pool, due.id).await,
            Err(error) => {
                let retry_in = backoff(due.attempts);
                tracing::warn!(
                    id = due.id,
                    attempts = due.attempts,
                    permanent = error.permanent,
                    %error,
                    "Could not mail a notification"
                );
                outbox::mark_failed(
                    &self.pool,
                    due.id,
                    &error.to_string(),
                    retry_in,
                    error.permanent,
                )
                .await
            }
        }
    }
}

/// How long to wait after the given failed attempt: 30 seconds, doubling each time, at most an
/// hour.
fn backoff(attempts: i32) -> Duration {
    let doublings = u32::try_from(attempts.saturating_sub(1))
        .unwrap_or(0)
        .min(7);
    Duration::from_secs(30 * 2_u64.pow(doublings)).min(Duration::from_secs(3600))
}

/// Tells the subscribers of every event whose sign-up has opened since the last time. Sign-up can
/// open without any request being made, when the opening time passes, so this runs on a timer.
///
/// Each event is claimed and its notices queued in one transaction, so an event is announced once
/// even with several servers, and not at all if queueing fails.
async fn announce_opened_signups(pool: &PgPool) -> sqlx::Result<()> {
    let now = clock::now();
    for id in events::open_unannounced(pool, now).await? {
        let mut tx = pool.begin().await?;
        let Some(mut event) = events::lock(&mut tx, &id, now).await? else {
            continue;
        };
        if !event.claim_new_tickets_announcement(now) {
            continue;
        }
        events::save(&mut tx, event.record()).await?;
        let subscribers = subscriptions::subscribers(&mut *tx, &id).await?;
        let notice = Notice::new_tickets(&event.record().name, &subscribers);
        notify::enqueue(&mut tx, &[notice]).await?;
        tx.commit().await?;
        tracing::info!(
            event = id.0,
            subscribers = subscribers.len(),
            "Announced opened sign-up"
        );
    }
    Ok(())
}

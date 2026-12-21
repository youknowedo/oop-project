//! The outbox: the notifications that are waiting to be mailed.
//!
//! A route writes its notifications in the same transaction as the change they report, so they
//! exist exactly when the change does. The worker in [`crate::worker`] mails them afterwards. A row
//! is claimed by pushing its next attempt into the future, which doubles as the lease that lets
//! another attempt take over if the server dies in the middle of a send.

use std::time::Duration;

use sqlx::{PgConnection, PgExecutor};

/// How many times a notification is tried before it is left alone.
pub const MAX_ATTEMPTS: i32 = 8;

/// How long a claimed notification is left alone, while it is being sent.
const LEASE: Duration = Duration::from_mins(5);

/// A notification that is due, with where it should go.
#[derive(Debug, sqlx::FromRow)]
pub struct Due {
    pub id: i64,
    pub user_id: String,
    /// The user's address, `None` if they have none.
    pub email: Option<String>,
    pub subject: String,
    pub body: String,
    /// How many times it has been claimed, this time included.
    pub attempts: i32,
}

/// Queues one notification per recipient, all with the same subject and body.
pub async fn enqueue(
    conn: &mut PgConnection,
    kind: &str,
    recipients: &[&str],
    subject: &str,
    body: &str,
) -> sqlx::Result<()> {
    sqlx::query(
        "insert into notification_outbox (kind, user_id, subject, body) \
         select $1, user_id, $3, $4 from unnest($2::text[]) as recipient(user_id) \
         where exists (select 1 from users where id = recipient.user_id)",
    )
    .bind(kind)
    .bind(recipients)
    .bind(subject)
    .bind(body)
    .execute(conn)
    .await?;
    Ok(())
}

/// Claims up to `limit` notifications that are due, oldest first.
///
/// `for update skip locked` lets several servers claim at once without waiting for or sending the
/// same rows twice.
pub async fn claim_due(executor: impl PgExecutor<'_>, limit: i64) -> sqlx::Result<Vec<Due>> {
    sqlx::query_as(
        "update notification_outbox o \
         set attempts = o.attempts + 1, next_attempt_at = now() + make_interval(secs => $3) \
         from (select id from notification_outbox \
               where sent_at is null and attempts < $1 and next_attempt_at <= now() \
               order by id limit $2 for update skip locked) due \
         where o.id = due.id \
         returning o.id, o.user_id, (select email from users where id = o.user_id) as email, \
                   o.subject, o.body, o.attempts",
    )
    .bind(MAX_ATTEMPTS)
    .bind(limit)
    .bind(LEASE.as_secs_f64())
    .fetch_all(executor)
    .await
}

/// Records that the notification was mailed.
pub async fn mark_sent(executor: impl PgExecutor<'_>, id: i64) -> sqlx::Result<()> {
    sqlx::query("update notification_outbox set sent_at = now(), last_error = null where id = $1")
        .bind(id)
        .execute(executor)
        .await?;
    Ok(())
}

/// Records why the notification could not be mailed, and when to try again. A notification that
/// can never work, such as one to an address the server refuses, is not tried again.
pub async fn mark_failed(
    executor: impl PgExecutor<'_>,
    id: i64,
    error: &str,
    retry_in: Duration,
    final_failure: bool,
) -> sqlx::Result<()> {
    sqlx::query(
        "update notification_outbox \
         set last_error = $2, next_attempt_at = now() + make_interval(secs => $3), \
             attempts = case when $4 then $5 else attempts end \
         where id = $1",
    )
    .bind(id)
    .bind(error)
    .bind(retry_in.as_secs_f64())
    .bind(final_failure)
    .bind(MAX_ATTEMPTS)
    .execute(executor)
    .await?;
    Ok(())
}

/// Removes a notification that has nowhere to go.
pub async fn delete(executor: impl PgExecutor<'_>, id: i64) -> sqlx::Result<()> {
    sqlx::query("delete from notification_outbox where id = $1")
        .bind(id)
        .execute(executor)
        .await?;
    Ok(())
}

/// Removes every notification that has not been mailed. Used when the server has no mail server
/// to send them to, so they do not pile up and flood the guests when one is set up.
pub async fn discard_unsent(executor: impl PgExecutor<'_>) -> sqlx::Result<u64> {
    Ok(
        sqlx::query("delete from notification_outbox where sent_at is null")
            .execute(executor)
            .await?
            .rows_affected(),
    )
}

/// Removes the notifications that were mailed, or given up on, more than 30 days ago.
pub async fn delete_old(executor: impl PgExecutor<'_>) -> sqlx::Result<u64> {
    Ok(sqlx::query(
        "delete from notification_outbox \
         where coalesce(sent_at, created_at) < now() - interval '30 days'",
    )
    .execute(executor)
    .await?
    .rows_affected())
}

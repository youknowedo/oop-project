//! The users who asked to be told when an event's sign-up opens.

use domain::{EventId, UserId};
use sqlx::{PgConnection, PgExecutor};

/// Whether the user asked to be told about the event.
pub async fn is_subscribed(
    executor: impl PgExecutor<'_>,
    event: &EventId,
    user: &UserId,
) -> sqlx::Result<bool> {
    sqlx::query_scalar(
        "select exists (select 1 from notification_subscriptions \
         where event_id = $1 and user_id = $2)",
    )
    .bind(&event.0)
    .bind(&user.0)
    .fetch_one(executor)
    .await
}

/// Starts or stops telling the user about the event.
pub async fn set(
    conn: &mut PgConnection,
    event: &EventId,
    user: &UserId,
    enabled: bool,
) -> sqlx::Result<()> {
    let sql = if enabled {
        "insert into notification_subscriptions (event_id, user_id) values ($1, $2) \
         on conflict (event_id, user_id) do nothing"
    } else {
        "delete from notification_subscriptions where event_id = $1 and user_id = $2"
    };
    sqlx::query(sql)
        .bind(&event.0)
        .bind(&user.0)
        .execute(conn)
        .await?;
    Ok(())
}

/// Everyone who asked to be told about the event.
pub async fn subscribers(
    executor: impl PgExecutor<'_>,
    event: &EventId,
) -> sqlx::Result<Vec<UserId>> {
    let ids: Vec<String> = sqlx::query_scalar(
        "select user_id from notification_subscriptions where event_id = $1 order by user_id",
    )
    .bind(&event.0)
    .fetch_all(executor)
    .await?;
    Ok(ids.into_iter().map(UserId).collect())
}

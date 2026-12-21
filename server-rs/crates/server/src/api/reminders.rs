//! The sign-up reminders: guests asking to be told when an event's sign-up opens. The telling is
//! done by [`crate::worker`].

use axum::extract::{Path, State};
use axum::routing::get;
use axum::{Json, Router};
use axum_extra::extract::WithRejection;
use domain::EventId;
use serde::{Deserialize, Serialize};
use sqlx::PgPool;

use super::events::lock_visible;
use super::session::CurrentUser;
use super::{ApiError, AppState};
use crate::clock;
use crate::db::{events, subscriptions};

pub fn routes() -> Router<AppState> {
    Router::new().route("/api/events/{id}/signup-reminder", get(status).put(set))
}

/// Whether the current user is told when sign-up opens, as `GET` and `PUT` answer.
#[derive(Serialize)]
struct Reminder {
    enabled: bool,
}

/// The body of `PUT /api/events/{id}/signup-reminder`.
#[derive(Deserialize)]
struct SetReminder {
    enabled: Option<bool>,
}

async fn status(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<Reminder>, ApiError> {
    let mut conn = pool.acquire().await?;
    let event = events::find(&mut conn, &EventId(id), clock::now())
        .await?
        .filter(|event| event.is_visible_to(Some(&account.user)))
        .ok_or(ApiError::NotFound)?;
    let enabled =
        subscriptions::is_subscribed(&mut *conn, &event.record().id, &account.user.id).await?;
    Ok(Json(Reminder { enabled }))
}

/// Turns the reminder on or off. Turning it on needs sign-up not to have opened yet.
///
/// The event is locked first, the same lock the announcer takes, so a request that arrives as
/// sign-up opens is either refused or announced to, never lost between the two.
async fn set(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    WithRejection(Json(body), _): WithRejection<Json<SetReminder>, ApiError>,
) -> Result<Json<Reminder>, ApiError> {
    let enabled = body
        .enabled
        .ok_or_else(|| ApiError::BadRequest("enabled is required".into()))?;
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let event = lock_visible(&mut tx, id, &account.user, now).await?;
    if enabled && !event.accepts_signup_reminder(now) {
        return Err(ApiError::BadRequest(
            "Signup reminders are unavailable for this event".into(),
        ));
    }
    let id: &EventId = &event.record().id;
    subscriptions::set(&mut tx, id, &account.user.id, enabled).await?;
    tx.commit().await?;
    Ok(Json(Reminder { enabled }))
}

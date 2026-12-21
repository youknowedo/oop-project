//! Who organizes an event: listing the organizers, and giving someone else the same access or
//! taking it away.

use axum::extract::{Path, Query, State};
use axum::routing::get;
use axum::{Json, Router};
use axum_extra::extract::WithRejection;
use domain::{EventId, UserId};
use serde::{Deserialize, Serialize};
use sqlx::PgPool;

use super::events::lock_visible;
use super::session::CurrentUser;
use super::{ApiError, AppState};
use crate::clock;
use crate::db::accounts::{self, Person};
use crate::db::events;

pub fn routes() -> Router<AppState> {
    Router::new()
        .route("/api/organizers", get(search))
        .route("/api/events/{id}/organizers", get(list))
        .route(
            "/api/events/{id}/organizers/{user_id}",
            axum::routing::put(add).delete(remove),
        )
}

/// One person who can manage an event, or who could be added to one.
///
/// `creator` is true for the user who created the event, and `group` is the name of the
/// organizing group if the user is in it. Neither of them can be removed. A search result is
/// neither.
#[derive(Serialize)]
pub struct OrganizerView {
    id: String,
    name: String,
    nick: String,
    creator: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    group: Option<String>,
}

#[derive(Deserialize)]
struct SearchQuery {
    #[serde(default)]
    q: String,
}

/// Users who can organize events, to pick one to add. At most 10, by name.
async fn search(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    WithRejection(Query(query), _): WithRejection<Query<SearchQuery>, ApiError>,
) -> Result<Json<Vec<OrganizerView>>, ApiError> {
    if !account.user.can_organize() {
        return Err(domain::Error::OrganizersOnly.into());
    }
    let people = accounts::search_organizers(&pool, &query.q, 10).await?;
    Ok(Json(
        people
            .into_iter()
            .map(|person| view(person, None, false))
            .collect(),
    ))
}

fn view(person: Person, group: Option<&str>, creator: bool) -> OrganizerView {
    OrganizerView {
        id: person.id,
        name: person.name,
        nick: person.nick,
        creator,
        group: group.filter(|_| person.in_group).map(str::to_owned),
    }
}

/// Everyone who can manage the event: the ones named, and the members of the organizing group
/// as of the last time their groups were fetched from Gamma.
async fn views(
    conn: &mut sqlx::PgConnection,
    event: &domain::Event,
) -> sqlx::Result<Vec<OrganizerView>> {
    let record = event.record();
    let ids: Vec<&str> = record
        .organizers
        .iter()
        .map(|organizer| organizer.0.as_str())
        .collect();
    let group = record.info.organizer.as_str();
    Ok(accounts::people(&mut *conn, &ids, group)
        .await?
        .into_iter()
        .map(|person| {
            let creator = record
                .poster
                .as_ref()
                .is_some_and(|poster| poster.0 == person.id);
            view(person, Some(group), creator)
        })
        .collect())
}

async fn list(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<Vec<OrganizerView>>, ApiError> {
    let mut conn = pool.acquire().await?;
    let event = events::find(&mut conn, &EventId(id), clock::now())
        .await?
        .filter(|event| event.is_visible_to(Some(&account.user)))
        .ok_or(ApiError::NotFound)?;
    if !event.is_managed_by(&account.user) {
        return Err(domain::Error::ManagersOnly.into());
    }
    Ok(Json(views(&mut conn, &event).await?))
}

/// Gives the user the same access to the event. Only someone who manages the event learns
/// whether a user ID exists.
async fn add(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
) -> Result<Json<Vec<OrganizerView>>, ApiError> {
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, &account.user, now).await?;
    if !event.is_managed_by(&account.user) {
        return Err(domain::Error::ManagersOnly.into());
    }
    let added = accounts::find(&mut *tx, &UserId(user_id))
        .await?
        .ok_or(ApiError::NotFound)?;
    event.add_organizer(&account.user, &added.user)?;
    events::save(&mut tx, event.record()).await?;
    let views = views(&mut tx, &event).await?;
    tx.commit().await?;
    Ok(Json(views))
}

/// Takes the access away again. The event's creator keeps it.
async fn remove(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
) -> Result<Json<Vec<OrganizerView>>, ApiError> {
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, &account.user, now).await?;
    if !event.is_managed_by(&account.user) {
        return Err(domain::Error::ManagersOnly.into());
    }
    event.remove_organizer(&account.user, &UserId(user_id))?;
    events::save(&mut tx, event.record()).await?;
    let views = views(&mut tx, &event).await?;
    tx.commit().await?;
    Ok(Json(views))
}

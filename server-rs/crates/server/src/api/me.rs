//! The current user's own account: `/api/me` and the routes under it.

use axum::extract::State;
use axum::http::{HeaderMap, StatusCode};
use axum::routing::{get, post};
use axum::{Json, Router};
use axum_extra::extract::{CookieJar, WithRejection};
use chrono::{DateTime, Utc};
use domain::Role;
use serde::{Deserialize, Serialize};
use sqlx::PgPool;

use super::session::{CurrentUser, UserBeforeConsent, log_out};
use super::{ApiError, AppState};
use crate::clock;
use crate::db::accounts::{self, Account, NOTICE_VERSION};
use crate::gamma;

pub fn routes() -> Router<AppState> {
    Router::new()
        .route("/api/me", get(me).put(update).delete(delete))
        .route("/api/me/consent", post(consent))
        .route("/api/me/data", get(data))
        .route("/api/me/groups", get(groups))
}

/// The JSON shape of a user, as they see themselves.
#[derive(Serialize)]
#[expect(
    clippy::struct_excessive_bools,
    reason = "the flags are the JSON the web app reads"
)]
#[serde(rename_all = "camelCase")]
pub struct UserView {
    id: String,
    name: String,
    nick: String,
    role: &'static str,
    can_organize: bool,
    groups: Vec<String>,
    food_preferences: Vec<String>,
    picture_url: Option<String>,
    notice_accepted: bool,
    food_consent: bool,
    show_in_participant_lists: bool,
}

impl From<&Account> for UserView {
    fn from(account: &Account) -> Self {
        Self {
            id: account.user.id.0.clone(),
            name: account.name.clone(),
            nick: account.nick.clone(),
            role: role_name(account.user.role()),
            can_organize: account.user.can_organize(),
            groups: account.user.groups.iter().cloned().collect(),
            food_preferences: account.food_preferences.iter().cloned().collect(),
            picture_url: account.picture_url.clone(),
            notice_accepted: account.has_accepted_notice(),
            food_consent: account.has_food_consent(),
            show_in_participant_lists: account.shown_in_participant_lists,
        }
    }
}

fn role_name(role: Role) -> &'static str {
    match role {
        Role::Student => "STUDENT",
        Role::Organizer => "ORGANIZER",
        Role::Admin => "ADMIN",
    }
}

async fn me(UserBeforeConsent(account): UserBeforeConsent) -> Json<UserView> {
    Json(UserView::from(&account))
}

/// Records that the user has read and accepts the current version of the privacy notice.
async fn consent(
    State(pool): State<PgPool>,
    UserBeforeConsent(account): UserBeforeConsent,
) -> Result<Json<UserView>, ApiError> {
    change(&pool, &account, |account| {
        account.accept_notice(Utc::now());
        Ok(())
    })
    .await
}

/// The body of `PUT /api/me`. A field that is left out is not changed.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct UpdateMe {
    food_preferences: Option<Vec<String>>,
    food_consent: Option<bool>,
    show_in_participant_lists: Option<bool>,
}

/// The food consent is applied first, so preferences can be saved in the same request that gives
/// it. Withdrawing it removes the preferences, and sending some together with that is refused.
async fn update(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    WithRejection(Json(body), _): WithRejection<Json<UpdateMe>, ApiError>,
) -> Result<Json<UserView>, ApiError> {
    change(&pool, &account, |account| {
        if let Some(shown) = body.show_in_participant_lists {
            account.shown_in_participant_lists = shown;
        }
        match body.food_consent {
            Some(true) => account.give_food_consent(Utc::now()),
            Some(false) => account.withdraw_food_consent(),
            None => {}
        }
        if let Some(preferences) = body.food_preferences {
            account.set_food_preferences(preferences)?;
        }
        Ok(())
    })
    .await
}

/// Applies the change to the stored account and saves it, or saves nothing if the change fails.
/// Changes to one account are made one at a time.
async fn change(
    pool: &PgPool,
    account: &Account,
    change: impl FnOnce(&mut Account) -> Result<(), ApiError>,
) -> Result<Json<UserView>, ApiError> {
    let mut tx = pool.begin().await?;
    let mut stored = accounts::lock(&mut tx, &account.user.id)
        .await?
        .ok_or(ApiError::Unauthorized)?;
    change(&mut stored)?;
    accounts::save(&mut tx, &stored).await?;
    tx.commit().await?;
    Ok(Json(UserView::from(&stored)))
}

/// Everything the app has stored about the user, for the page where they see their data. The
/// email address is only shown here, but it is stored, so it is included.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct MyData {
    id: String,
    name: String,
    nick: String,
    email: Option<String>,
    cid: Option<String>,
    picture_url: Option<String>,
    role: &'static str,
    groups: Vec<String>,
    food_preferences: Vec<String>,
    consented_at: Option<DateTime<Utc>>,
    accepted_notice_version: Option<i32>,
    current_notice_version: i32,
    food_consent: bool,
    show_in_participant_lists: bool,
    registrations: Vec<RegistrationEntry>,
    organized_events: Vec<EventEntry>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct RegistrationEntry {
    event_id: String,
    event_name: String,
    status: String,
    checked_in_at: Option<domain::DateTime>,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct EventEntry {
    event_id: String,
    event_name: String,
    creator: bool,
}

async fn data(
    State(pool): State<PgPool>,
    UserBeforeConsent(account): UserBeforeConsent,
) -> Result<Json<MyData>, ApiError> {
    let registrations = accounts::registrations(&pool, &account.user.id).await?;
    let organized = accounts::organized_events(&pool, &account.user.id).await?;
    Ok(Json(MyData {
        role: role_name(account.user.role()),
        groups: account.user.groups.iter().cloned().collect(),
        food_preferences: account.food_preferences.iter().cloned().collect(),
        current_notice_version: NOTICE_VERSION,
        food_consent: account.has_food_consent(),
        registrations: registrations
            .into_iter()
            .map(|registration| RegistrationEntry {
                event_id: registration.event_id,
                event_name: registration.event_name,
                status: registration.status,
                checked_in_at: registration.checked_in_at,
            })
            .collect(),
        organized_events: organized
            .into_iter()
            .map(|event| EventEntry {
                event_id: event.event_id,
                event_name: event.event_name,
                creator: event.creator,
            })
            .collect(),
        id: account.user.id.0,
        name: account.name,
        nick: account.nick,
        email: account.email,
        cid: account.cid,
        picture_url: account.picture_url,
        consented_at: account.consented_at,
        accepted_notice_version: account.notice_version,
        show_in_participant_lists: account.shown_in_participant_lists,
    }))
}

/// The JSON shape of a group the user is in, and their post there.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct GroupView {
    name: String,
    super_group: String,
    post: String,
}

/// The user's groups, asked from Gamma every time so a change there shows up directly. The super
/// groups are stored, since they decide what the user may organize, and the authorities are
/// refreshed too. Users who are not in Gamma, such as the dev users, have no groups.
async fn groups(
    State(app): State<AppState>,
    CurrentUser(account): CurrentUser,
) -> Result<Json<Vec<GroupView>>, ApiError> {
    let id = &account.user.id;
    let Some(gamma) = app.gamma.as_ref().filter(|_| gamma::is_gamma_id(id)) else {
        return Ok(Json(Vec::new()));
    };
    let (groups, authorities) = tokio::join!(gamma.fetch_groups(id), gamma.fetch_authorities(id));
    let authorities = authorities
        .inspect_err(|error| tracing::warn!("Gamma authority lookup failed: {error}"))
        .ok()
        .flatten();
    let groups = groups
        .inspect_err(|error| tracing::warn!("Gamma group lookup failed: {error}"))
        .map_err(|_| ApiError::GammaUnavailable("Could not get the groups from Gamma"))?;

    let mut tx = app.pool.begin().await?;
    if let Some(mut stored) = accounts::lock(&mut tx, id).await? {
        if let Some(groups) = &groups {
            stored.set_groups(gamma::super_groups(groups));
        }
        if let Some(authorities) = authorities {
            stored.user.authorities = authorities;
        }
        accounts::save(&mut tx, &stored).await?;
    }
    tx.commit().await?;

    Ok(Json(
        groups
            .unwrap_or_default()
            .into_iter()
            .map(|group| GroupView {
                name: group.group,
                super_group: group.super_group,
                post: group.post,
            })
            .collect(),
    ))
}

/// Deletes the account and everything that identifies the user, see [`accounts::delete`], ends
/// the login and removes the browser's cookie.
async fn delete(
    State(pool): State<PgPool>,
    headers: HeaderMap,
    jar: CookieJar,
    UserBeforeConsent(account): UserBeforeConsent,
) -> Result<(CookieJar, StatusCode), ApiError> {
    let mut tx = pool.begin().await?;
    accounts::delete(&mut tx, &account.user.id, clock::now()).await?;
    tx.commit().await?;
    Ok((log_out(&pool, &headers, jar).await?, StatusCode::NO_CONTENT))
}

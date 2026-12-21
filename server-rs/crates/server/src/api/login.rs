//! Logging in and out.
//!
//! Gamma login:
//!
//! 1. `GET /api/login/gamma?next=<path>` sends the browser to Gamma. A random `state` and PKCE
//!    verifier are kept in a cookie for ten minutes, with the page to come back to, since Gamma
//!    only returns the state. The callback checks the state, so it only continues a login this
//!    browser started.
//! 2. Gamma sends the browser back to `GET /api/login/gamma/callback` with a code, which the
//!    server exchanges for the user's identity. The user is stored if new, gets what Gamma says
//!    about them, is logged in and is sent on to the web app at `WEB_ORIGIN`.
//!
//! Who is an admin or an organizer is decided in Gamma, by the user's authorities on this client
//! and their groups. Both are fetched at every login and kept from last time when Gamma cannot
//! answer.
//!
//! Dev login, `POST /api/dev/login`, logs in as one of the dev users without a password. It only
//! exists when `DEV_LOGIN` is on.

use std::collections::BTreeSet;

use axum::extract::{Query, State};
use axum::http::{HeaderMap, StatusCode};
use axum::response::{IntoResponse, Redirect, Response};
use axum::routing::{get, post};
use axum::{Json, Router};
use axum_extra::extract::CookieJar;
use axum_extra::extract::WithRejection;
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use domain::{Authority, UserId};
use serde::Deserialize;
use sqlx::PgPool;

use super::me::UserView;
use super::session::{self, log_in, log_out};
use super::{ApiError, AppState};
use crate::db::{accounts, sessions};
use crate::gamma::{self, Gamma};

const LOGIN_COOKIE: &str = "commit_gamma_login";
const LOGIN_COOKIE_PATH: &str = "/api/login/gamma";
const LOGIN_COOKIE_SECONDS: i64 = 10 * 60;

/// The dev users: ID, name, nick and authority.
const DEV_USERS: [(&str, &str, &str, Option<Authority>); 3] = [
    (
        "organizer",
        "Olivia Organizer",
        "Olivia",
        Some(Authority::Organizer),
    ),
    ("student", "Sam Student", "Sam", None),
    ("admin", "Ada Admin", "Ada", Some(Authority::Admin)),
];

/// `POST /api/logout`, and the Gamma routes when Gamma is set up.
pub fn routes(gamma: bool) -> Router<AppState> {
    let router = Router::new().route("/api/logout", post(logout));
    if gamma {
        router
            .route("/api/login/gamma", get(start_gamma_login))
            .route("/api/login/gamma/callback", get(gamma_callback))
    } else {
        router
    }
}

/// `POST /api/dev/login`.
pub fn dev_routes() -> Router<AppState> {
    Router::new().route("/api/dev/login", post(dev_login))
}

/// With dev login on, stores the dev users that are missing. With it off, ends their sessions, so
/// a login from when it was on stops working.
pub async fn prepare_dev_users(pool: &PgPool, dev_login: bool) -> sqlx::Result<()> {
    if dev_login {
        let mut tx = pool.begin().await?;
        for (id, name, nick, authority) in DEV_USERS {
            let authorities: BTreeSet<Authority> = authority.into_iter().collect();
            accounts::add_if_missing(&mut tx, id, name, nick, &authorities).await?;
        }
        tx.commit().await
    } else {
        let ids = DEV_USERS.map(|(id, ..)| id);
        sessions::end_all_for(pool, &ids).await
    }
}

/// Logging out works without a session too, so a browser holding an expired cookie can get rid
/// of it.
async fn logout(
    State(pool): State<PgPool>,
    headers: HeaderMap,
    jar: CookieJar,
) -> Result<(CookieJar, StatusCode), ApiError> {
    Ok((log_out(&pool, &headers, jar).await?, StatusCode::NO_CONTENT))
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct DevLogin {
    user_id: String,
}

async fn dev_login(
    State(pool): State<PgPool>,
    headers: HeaderMap,
    jar: CookieJar,
    WithRejection(Json(body), _): WithRejection<Json<DevLogin>, ApiError>,
) -> Result<(CookieJar, Json<UserView>), ApiError> {
    let id = UserId(body.user_id);
    let account = if DEV_USERS.iter().any(|(dev, ..)| *dev == id.0) {
        accounts::find(&pool, &id).await?
    } else {
        None
    };
    let account = account.ok_or(ApiError::NotFound)?;
    let jar = log_in(&pool, &headers, jar, &id).await?;
    Ok((jar, Json(UserView::from(&account))))
}

#[derive(Deserialize)]
struct StartLogin {
    next: Option<String>,
}

/// The cookie holds `<state>.<verifier>.<next>`, with the return path in URL-safe base64 since
/// it may contain dots.
async fn start_gamma_login(
    State(app): State<AppState>,
    headers: HeaderMap,
    jar: CookieJar,
    Query(query): Query<StartLogin>,
) -> Result<(CookieJar, Redirect), ApiError> {
    let gamma = gamma_of(&app)?;
    let state = sessions::random_token();
    let verifier = sessions::random_token();
    let next = URL_SAFE_NO_PAD.encode(return_path(query.next.as_deref()));
    let jar = jar.add(session::cookie(
        &headers,
        LOGIN_COOKIE,
        format!("{state}.{verifier}.{next}"),
        LOGIN_COOKIE_PATH,
        LOGIN_COOKIE_SECONDS,
    ));
    Ok((jar, Redirect::to(&gamma.authorize_url(&state, &verifier))))
}

/// The routes that use it are only added when Gamma is set up.
fn gamma_of(app: &AppState) -> Result<&Gamma, ApiError> {
    app.gamma.as_ref().ok_or(ApiError::NotFound)
}

#[derive(Deserialize)]
struct Callback {
    state: Option<String>,
    code: Option<String>,
    error: Option<String>,
}

/// The login this browser started, from its cookie.
struct StartedLogin {
    state: String,
    verifier: String,
    next: String,
}

impl StartedLogin {
    fn from_jar(jar: &CookieJar) -> Option<Self> {
        let value = jar.get(LOGIN_COOKIE)?.value().to_owned();
        let mut parts = value.splitn(3, '.');
        let (state, verifier, next) = (parts.next()?, parts.next()?, parts.next()?);
        let next = URL_SAFE_NO_PAD
            .decode(next)
            .ok()
            .and_then(|bytes| String::from_utf8(bytes).ok());
        Some(Self {
            state: state.to_owned(),
            verifier: verifier.to_owned(),
            next: return_path(next.as_deref()).to_owned(),
        })
    }
}

/// A refusal from Gamma, for example because the user pressed cancel there, or a failure to
/// reach it, sends the browser back to the web app's login page, which says the login did not
/// work.
async fn gamma_callback(
    State(app): State<AppState>,
    headers: HeaderMap,
    jar: CookieJar,
    Query(query): Query<Callback>,
) -> Result<Response, ApiError> {
    let started = StartedLogin::from_jar(&jar);
    let jar = jar.add(session::cookie(
        &headers,
        LOGIN_COOKIE,
        String::new(),
        LOGIN_COOKIE_PATH,
        0,
    ));
    if query.error.is_some() {
        let next = started.map_or_else(|| "/".to_owned(), |started| started.next);
        return Ok((jar, failed(&app.web_origin, &next)).into_response());
    }
    let started = started.ok_or_else(|| {
        ApiError::BadRequest("No Gamma login was started in this browser".to_owned())
    })?;
    if !constant_time_eq(
        started.state.as_bytes(),
        query.state.unwrap_or_default().as_bytes(),
    ) {
        return Err(ApiError::BadRequest(
            "The Gamma login does not match the one this browser started".to_owned(),
        ));
    }
    let code = query
        .code
        .ok_or_else(|| ApiError::BadRequest("Gamma sent no code".to_owned()))?;
    let gamma = gamma_of(&app)?;

    let profile = match gamma.fetch_profile(&code, &started.verifier).await {
        Ok(profile) => profile,
        Err(error) => {
            tracing::warn!("Gamma login failed: {error}");
            return Ok((jar, failed(&app.web_origin, &started.next)).into_response());
        }
    };
    let id = profile.id.clone();
    let (groups, authorities) = tokio::join!(gamma.fetch_groups(&id), gamma.fetch_authorities(&id));
    let groups = groups
        .inspect_err(|error| tracing::warn!("Gamma group lookup failed at login: {error}"))
        .ok()
        .flatten()
        .map(|groups| gamma::super_groups(&groups));
    let authorities = authorities
        .inspect_err(|error| tracing::warn!("Gamma authority lookup failed at login: {error}"))
        .ok()
        .flatten();

    let mut tx = app.pool.begin().await?;
    accounts::save_gamma_login(&mut tx, profile, groups, authorities).await?;
    tx.commit().await?;
    let jar = log_in(&app.pool, &headers, jar, &id).await?;
    let to = format!("{}{}", app.web_origin, started.next);
    Ok((jar, Redirect::to(&to)).into_response())
}

/// The web app's login page, with the page to come back to, so another try still ends up there.
fn failed(web_origin: &str, next: &str) -> Redirect {
    let next: String = form_urlencoded::byte_serialize(next.as_bytes()).collect();
    Redirect::to(&format!("{web_origin}/login?gamma=failed&next={next}"))
}

/// Only paths on this site are followed, so a crafted link cannot send someone elsewhere after
/// login. Anything else goes to the start page. A path starts with one `/`, not `//` or `/\`,
/// which browsers read as another host, and holds only characters that are safe in a URL.
fn return_path(next: Option<&str>) -> &str {
    let Some(next) = next else { return "/" };
    let mut chars = next.chars();
    let safe = chars.next() == Some('/')
        && !next[1..].starts_with(['/', '\\'])
        && chars.all(|c| c.is_ascii_alphanumeric() || "_-./%?=&+~:,@!*'()#".contains(c));
    if safe { next } else { "/" }
}

/// Compares the states without leaking through timing how much of them matched.
fn constant_time_eq(a: &[u8], b: &[u8]) -> bool {
    a.len() == b.len() && a.iter().zip(b).fold(0, |diff, (x, y)| diff | (x ^ y)) == 0
}

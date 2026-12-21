//! The login session in the browser, and who is making a request.
//!
//! The browser keeps the session token in the `commit_session` cookie. Every way of logging in
//! calls [`log_in`] once it knows who the user is. Routes find the user with one of the
//! extractors: [`CurrentUser`] for almost every route, [`MaybeUser`] for routes that also work
//! without login, and [`UserBeforeConsent`] for the routes a user needs before accepting the
//! privacy notice.

use axum::extract::{FromRef, FromRequestParts};
use axum::http::HeaderMap;
use axum::http::request::Parts;
use axum_extra::extract::CookieJar;
use axum_extra::extract::cookie::{Cookie, SameSite};
use domain::UserId;
use sqlx::PgPool;

use super::ApiError;
use crate::db::accounts::Account;
use crate::db::sessions;

const COOKIE: &str = "commit_session";

/// The user making the request, who has accepted the current privacy notice. Answers 401 when
/// nobody is logged in and 403 before the user has accepted, so nothing but the routes that take
/// [`UserBeforeConsent`] works until they do.
pub struct CurrentUser(pub Account);

/// The user making the request, whether or not they have accepted the privacy notice. Only for
/// the routes about consent and the user's own data, since they are how the user gets to know what
/// is stored and to accept or refuse. Answers 401 when nobody is logged in.
pub struct UserBeforeConsent(pub Account);

/// The user making the request, if they are logged in and have accepted the privacy notice. For
/// the routes that work without login. A session that is unknown, ended or expired counts as not
/// logged in.
#[expect(
    dead_code,
    reason = "the event routes, which work without login, are not ported yet"
)]
pub struct MaybeUser(pub Option<Account>);

impl<S> FromRequestParts<S> for MaybeUser
where
    PgPool: FromRef<S>,
    S: Send + Sync,
{
    type Rejection = ApiError;

    async fn from_request_parts(parts: &mut Parts, state: &S) -> Result<Self, Self::Rejection> {
        let account = logged_in(parts, state).await?;
        Ok(Self(account.filter(Account::has_accepted_notice)))
    }
}

impl<S> FromRequestParts<S> for UserBeforeConsent
where
    PgPool: FromRef<S>,
    S: Send + Sync,
{
    type Rejection = ApiError;

    async fn from_request_parts(parts: &mut Parts, state: &S) -> Result<Self, Self::Rejection> {
        let account = logged_in(parts, state).await?;
        account.map(Self).ok_or(ApiError::Unauthorized)
    }
}

impl<S> FromRequestParts<S> for CurrentUser
where
    PgPool: FromRef<S>,
    S: Send + Sync,
{
    type Rejection = ApiError;

    async fn from_request_parts(parts: &mut Parts, state: &S) -> Result<Self, Self::Rejection> {
        let UserBeforeConsent(account) =
            UserBeforeConsent::from_request_parts(parts, state).await?;
        if account.has_accepted_notice() {
            Ok(Self(account))
        } else {
            Err(ApiError::NoticeNotAccepted)
        }
    }
}

async fn logged_in<S>(parts: &Parts, state: &S) -> Result<Option<Account>, ApiError>
where
    PgPool: FromRef<S>,
{
    let Some(token) = CookieJar::from_headers(&parts.headers)
        .get(COOKIE)
        .map(|cookie| cookie.value().to_owned())
    else {
        return Ok(None);
    };
    Ok(sessions::find(&PgPool::from_ref(state), &token).await?)
}

/// Starts a session for the user and adds its cookie. A session the browser already had is ended.
pub async fn log_in(
    pool: &PgPool,
    headers: &HeaderMap,
    jar: CookieJar,
    user: &UserId,
) -> Result<CookieJar, ApiError> {
    let mut tx = pool.begin().await?;
    if let Some(old) = jar.get(COOKIE) {
        sessions::end(&mut *tx, old.value()).await?;
    }
    let token = sessions::start(&mut tx, user).await?;
    tx.commit().await?;
    Ok(jar.add(cookie(
        headers,
        COOKIE,
        token,
        "/",
        sessions::LIFETIME.num_seconds(),
    )))
}

/// Ends the browser's session, if any, and removes its cookie.
pub async fn log_out(
    pool: &PgPool,
    headers: &HeaderMap,
    jar: CookieJar,
) -> Result<CookieJar, ApiError> {
    if let Some(old) = jar.get(COOKIE) {
        sessions::end(pool, old.value()).await?;
    }
    Ok(jar.add(cookie(headers, COOKIE, String::new(), "/", 0)))
}

/// A cookie the browser sends back to this site only.
///
/// `HttpOnly` hides it from scripts, and `SameSite=Lax` keeps other sites from sending it with
/// their requests while still allowing it when the user follows a link here, such as back from
/// Gamma. `Secure` is left out only when the server is addressed as localhost, where it is served
/// over plain http and some browsers would refuse to store it. The server cannot see whether the
/// proxy in front of it was reached over https, but a deployed server is never addressed as
/// localhost.
pub fn cookie(
    headers: &HeaderMap,
    name: &'static str,
    value: String,
    path: &'static str,
    max_age_seconds: i64,
) -> Cookie<'static> {
    Cookie::build((name, value))
        .path(path)
        .max_age(cookie::time::Duration::seconds(max_age_seconds))
        .http_only(true)
        .same_site(SameSite::Lax)
        .secure(!is_local(headers))
        .build()
}

/// Whether the `Host` header is `localhost`, `127.0.0.1` or `[::1]`, with or without a port.
fn is_local(headers: &HeaderMap) -> bool {
    let Some(host) = headers.get("host").and_then(|host| host.to_str().ok()) else {
        return false;
    };
    let name = match host.rsplit_once(':') {
        Some((name, port)) if !port.is_empty() && port.bytes().all(|b| b.is_ascii_digit()) => name,
        _ => host,
    };
    matches!(name, "localhost" | "127.0.0.1" | "[::1]")
}

//! Who is logged in, stored so that logins survive a restart.
//!
//! A session is a random token that only the browser that logged in is given. Only its SHA-256
//! is stored, as lower-case hex, so reading the table gives nobody a token they can log in with.
//! How the user proved who they are is not decided here: every way of logging in calls [`start`].

use std::fmt::Write;

use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use chrono::{TimeDelta, Utc};
use domain::UserId;
use sha2::{Digest, Sha256};
use sqlx::{PgConnection, PgExecutor};

use super::accounts::{ACCOUNT_COLUMNS, Account, fetch_optional};

/// How long a login lasts. Using it does not extend it.
pub const LIFETIME: TimeDelta = TimeDelta::days(7);

/// Starts a session for a stored user and returns its token, which cannot be read back later.
/// Also removes the sessions that have expired.
pub async fn start(conn: &mut PgConnection, user: &UserId) -> sqlx::Result<String> {
    let token = random_token();
    let now = Utc::now();
    sqlx::query("delete from login_sessions where expires_at <= $1")
        .bind(now)
        .execute(&mut *conn)
        .await?;
    sqlx::query("insert into login_sessions (token_hash, user_id, expires_at) values ($1, $2, $3)")
        .bind(hash(&token))
        .bind(&user.0)
        .bind(now + LIFETIME)
        .execute(&mut *conn)
        .await?;
    Ok(token)
}

/// The account logged in with the token, or `None` if the token is unknown, ended or expired.
pub async fn find(executor: impl PgExecutor<'_>, token: &str) -> sqlx::Result<Option<Account>> {
    let query = format!(
        "select {ACCOUNT_COLUMNS} from login_sessions s join users u on u.id = s.user_id \
         where s.token_hash = $1 and s.expires_at > now()"
    );
    fetch_optional(executor, query, &hash(token)).await
}

/// Ends the session with the token, if there is one.
pub async fn end(executor: impl PgExecutor<'_>, token: &str) -> sqlx::Result<()> {
    sqlx::query("delete from login_sessions where token_hash = $1")
        .bind(hash(token))
        .execute(executor)
        .await?;
    Ok(())
}

/// Ends every session of these users.
pub async fn end_all_for(executor: impl PgExecutor<'_>, users: &[&str]) -> sqlx::Result<()> {
    sqlx::query("delete from login_sessions where user_id = any($1)")
        .bind(users)
        .execute(executor)
        .await?;
    Ok(())
}

/// 32 bytes from a cryptographically secure generator, in URL-safe base64 without padding.
pub fn random_token() -> String {
    let mut bytes = [0u8; 32];
    rand::fill(&mut bytes);
    URL_SAFE_NO_PAD.encode(bytes)
}

fn hash(token: &str) -> String {
    Sha256::digest(token.as_bytes())
        .iter()
        .fold(String::with_capacity(64), |mut hex, byte| {
            write!(hex, "{byte:02x}").expect("writing to a String succeeds");
            hex
        })
}

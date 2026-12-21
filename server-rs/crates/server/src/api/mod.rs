//! The HTTP API under `/api`.

mod error;
mod events;
mod health;
mod login;
mod me;
mod organizers;
mod reminders;
mod session;
mod signups;
mod wall_time;

use axum::Router;
use axum::extract::FromRef;
use sqlx::PgPool;
use tower_http::trace::TraceLayer;

use crate::gamma::Gamma;
use error::ApiError;
pub use login::prepare_dev_users;

/// What the routes share. Handlers that only need the database take `State<PgPool>`.
#[derive(Clone)]
pub struct AppState {
    pub pool: PgPool,
    /// `None` when Gamma login is not set up.
    pub gamma: Option<Gamma>,
    /// Where the browser lands after logging in with Gamma, such as `https://commit.chalmers.it`.
    pub web_origin: String,
}

impl FromRef<AppState> for PgPool {
    fn from_ref(state: &AppState) -> Self {
        state.pool.clone()
    }
}

/// The routes, with `POST /api/dev/login` only when `dev_login` is on.
pub fn router(state: AppState, dev_login: bool) -> Router {
    let mut router = Router::new()
        .merge(health::routes())
        .merge(login::routes(state.gamma.is_some()))
        .merge(me::routes())
        .merge(events::routes())
        .merge(organizers::routes())
        .merge(signups::routes())
        .merge(reminders::routes());
    if dev_login {
        router = router.merge(login::dev_routes());
    }
    router
        .fallback(|| async { ApiError::NotFound })
        .layer(TraceLayer::new_for_http())
        .with_state(state)
}

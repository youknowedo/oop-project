//! The HTTP API under `/api`.

mod error;
mod health;

use axum::Router;
use axum::extract::DefaultBodyLimit;
use sqlx::PgPool;
use tower_http::trace::TraceLayer;

use error::ApiError;

/// The largest request body accepted, larger than any file a route takes, so a route can explain
/// its own limit.
const MAX_BODY_BYTES: usize = 3 * 1024 * 1024;

/// What every route can reach.
#[derive(Clone)]
pub struct AppState {
    pub pool: PgPool,
}

/// All routes. An unknown path answers 404 and a known path with the wrong method 405, both with
/// the usual error body, since the web app tells them apart.
pub fn router(pool: PgPool) -> Router {
    Router::new()
        .merge(health::routes())
        .fallback(|| async { ApiError::not_found("Not found") })
        .method_not_allowed_fallback(|| async {
            ApiError::new(
                axum::http::StatusCode::METHOD_NOT_ALLOWED,
                "Method not allowed",
            )
        })
        .layer(DefaultBodyLimit::max(MAX_BODY_BYTES))
        .layer(TraceLayer::new_for_http())
        .with_state(AppState { pool })
}

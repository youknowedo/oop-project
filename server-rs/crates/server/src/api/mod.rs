//! The HTTP API under `/api`.

mod error;
mod health;

use axum::Router;
use sqlx::PgPool;
use tower_http::trace::TraceLayer;

use error::ApiError;

/// What every route can reach.
#[derive(Clone)]
pub struct AppState {
    pub pool: PgPool,
}

pub fn router(pool: PgPool) -> Router {
    Router::new()
        .merge(health::routes())
        .fallback(|| async { ApiError::NotFound })
        .layer(TraceLayer::new_for_http())
        .with_state(AppState { pool })
}

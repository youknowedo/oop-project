//! The HTTP API under `/api`.

mod error;
mod health;

use axum::Router;
use sqlx::PgPool;
use tower_http::trace::TraceLayer;

use error::ApiError;

pub fn router(pool: PgPool) -> Router {
    Router::new()
        .merge(health::routes())
        .fallback(|| async { ApiError::NotFound })
        .layer(TraceLayer::new_for_http())
        .with_state(pool)
}

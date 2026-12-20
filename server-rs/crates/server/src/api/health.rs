//! `GET /api/health`, for the deployment to check that the server is up.

use axum::extract::State;
use axum::routing::get;
use axum::{Json, Router};
use serde_json::{Value, json};

use super::{ApiError, AppState};

pub fn routes() -> Router<AppState> {
    Router::new().route("/api/health", get(health))
}

/// Answers `{"status": "ok"}` when the database answers too, and 500 otherwise.
async fn health(State(state): State<AppState>) -> Result<Json<Value>, ApiError> {
    sqlx::query("select 1").execute(&state.pool).await?;
    Ok(Json(json!({ "status": "ok" })))
}

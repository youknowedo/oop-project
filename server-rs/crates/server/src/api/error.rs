//! Error responses, as RFC 9457 problem details.

use axum::Json;
use axum::http::StatusCode;
use axum::http::header::CONTENT_TYPE;
use axum::response::{IntoResponse, Response};
use serde::Serialize;

/// What a route can fail with, answered as `application/problem+json` (RFC 9457).
///
/// The body's `type` is what clients match on, so it never changes once published:
///
/// - A problem that its HTTP status describes well enough, such as a 404, has the type
///   `about:blank` and the status's reason phrase as `title`.
/// - A problem specific to this app gets a relative URI reference of the form
///   `/problems/<name>`, such as `/problems/signup-closed`, with `<name>` in kebab case, and a
///   short English `title` that is the same for every occurrence.
///
/// `detail` explains this occurrence in English, for developers and logs. The web app shows its
/// own messages, chosen by `type`.
#[derive(Debug, thiserror::Error)]
pub enum ApiError {
    #[error("Not found")]
    NotFound,
    /// A bug or an outage: logged, and answered as a 500 without the details.
    #[error(transparent)]
    Database(#[from] sqlx::Error),
}

impl IntoResponse for ApiError {
    fn into_response(self) -> Response {
        match &self {
            Self::NotFound => Problem::about_blank(StatusCode::NOT_FOUND),
            Self::Database(error) => {
                tracing::error!("{error}");
                Problem::about_blank(StatusCode::INTERNAL_SERVER_ERROR)
            }
        }
        .into_response()
    }
}

/// An RFC 9457 problem details object.
#[derive(Debug, Serialize)]
struct Problem {
    #[serde(rename = "type")]
    kind: &'static str,
    title: &'static str,
    status: u16,
    #[serde(skip_serializing_if = "Option::is_none")]
    detail: Option<String>,
}

impl Problem {
    /// A problem that `status` alone describes: type `about:blank`, titled with the reason phrase.
    fn about_blank(status: StatusCode) -> Self {
        Self {
            kind: "about:blank",
            title: status.canonical_reason().unwrap_or_default(),
            status: status.as_u16(),
            detail: None,
        }
    }
}

impl IntoResponse for Problem {
    fn into_response(self) -> Response {
        let status = StatusCode::from_u16(self.status).unwrap_or(StatusCode::INTERNAL_SERVER_ERROR);
        (
            status,
            [(CONTENT_TYPE, "application/problem+json")],
            Json(self),
        )
            .into_response()
    }
}

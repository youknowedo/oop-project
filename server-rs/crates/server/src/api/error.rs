//! Error responses, as RFC 9457 problem details.

use axum::Json;
use axum::extract::rejection::{JsonRejection, QueryRejection};
use axum::http::StatusCode;
use axum::http::header::CONTENT_TYPE;
use axum::response::{IntoResponse, Response};
use domain::ErrorKind;
use serde::Serialize;
use std::borrow::Cow;

use crate::db::accounts::AccountError;
use crate::db::banners::BannerError;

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
    /// A request the route cannot use, such as a body that is not the JSON it takes. The detail
    /// says why.
    #[error("{0}")]
    BadRequest(String),
    #[error("Not logged in")]
    Unauthorized,
    /// The user has not accepted the current privacy notice, which every route but the ones about
    /// consent and the user's own data needs.
    #[error("The user has not accepted the privacy notice")]
    NoticeNotAccepted,
    #[error(transparent)]
    Account(#[from] AccountError),
    #[error("Not found")]
    NotFound,
    /// A change the rules of events, sign-ups and questions do not allow. Its [`domain::Error::code`]
    /// is the problem's type and its message the detail.
    #[error(transparent)]
    Rules(#[from] domain::Error),
    #[error(transparent)]
    Banner(#[from] BannerError),
    /// Gamma did not answer a request the route needs. The detail says what was asked.
    #[error("{0}")]
    GammaUnavailable(&'static str),
    /// A bug or an outage: logged, and answered as a 500 without the details.
    #[error(transparent)]
    Database(#[from] sqlx::Error),
}

/// A query string that is not what the route takes.
impl From<QueryRejection> for ApiError {
    fn from(rejection: QueryRejection) -> Self {
        Self::BadRequest(rejection.body_text())
    }
}

/// A body that is not the JSON the route takes.
impl From<JsonRejection> for ApiError {
    fn from(rejection: JsonRejection) -> Self {
        Self::BadRequest(rejection.body_text())
    }
}

impl IntoResponse for ApiError {
    fn into_response(self) -> Response {
        match &self {
            Self::BadRequest(_) => {
                Problem::about_blank(StatusCode::BAD_REQUEST).with_detail(self.to_string())
            }
            Self::Unauthorized => Problem::about_blank(StatusCode::UNAUTHORIZED),
            Self::NoticeNotAccepted => Problem {
                kind: Cow::Borrowed("/problems/notice-not-accepted"),
                title: Cow::Borrowed("The privacy notice has not been accepted"),
                status: StatusCode::FORBIDDEN.as_u16(),
                detail: None,
            },
            Self::Account(AccountError::NoFoodConsent) => Problem {
                kind: Cow::Borrowed("/problems/no-food-consent"),
                title: Cow::Borrowed("Food preferences need the user's consent"),
                status: StatusCode::BAD_REQUEST.as_u16(),
                detail: None,
            },
            Self::NotFound => Problem::about_blank(StatusCode::NOT_FOUND),
            Self::Rules(error) => {
                let (status, title) = match error.kind() {
                    ErrorKind::Invalid => (StatusCode::BAD_REQUEST, "The input breaks a rule"),
                    ErrorKind::Conflict => (
                        StatusCode::CONFLICT,
                        "The state of the event does not allow this",
                    ),
                    ErrorKind::Forbidden => (StatusCode::FORBIDDEN, "Not allowed"),
                };
                Problem {
                    kind: Cow::Owned(format!("/problems/{}", error.code())),
                    title: Cow::Borrowed(title),
                    status: status.as_u16(),
                    detail: None,
                }
                .with_detail(error.to_string())
            }
            Self::Banner(error) => Problem {
                kind: Cow::Borrowed(match error {
                    BannerError::TooLarge => "/problems/banner-too-large",
                    BannerError::NotAnImage => "/problems/banner-not-an-image",
                }),
                title: Cow::Borrowed("The file cannot be a banner"),
                status: match error {
                    BannerError::TooLarge => StatusCode::PAYLOAD_TOO_LARGE,
                    BannerError::NotAnImage => StatusCode::UNSUPPORTED_MEDIA_TYPE,
                }
                .as_u16(),
                detail: None,
            }
            .with_detail(error.to_string()),
            Self::GammaUnavailable(_) => {
                Problem::about_blank(StatusCode::BAD_GATEWAY).with_detail(self.to_string())
            }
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
    kind: Cow<'static, str>,
    title: Cow<'static, str>,
    status: u16,
    #[serde(skip_serializing_if = "Option::is_none")]
    detail: Option<String>,
}

impl Problem {
    /// A problem that `status` alone describes: type `about:blank`, titled with the reason phrase.
    fn about_blank(status: StatusCode) -> Self {
        Self {
            kind: Cow::Borrowed("about:blank"),
            title: Cow::Borrowed(status.canonical_reason().unwrap_or_default()),
            status: status.as_u16(),
            detail: None,
        }
    }

    fn with_detail(self, detail: String) -> Self {
        Self {
            detail: Some(detail),
            ..self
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

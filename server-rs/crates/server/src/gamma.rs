//! Talks to Gamma, the IT section's account system, as an OIDC client using the
//! authorization code flow with PKCE (RFC 7636). The endpoints are the ones Gamma lists at
//! `/.well-known/openid-configuration`.
//!
//! Gamma puts neither groups nor authorities in its tokens or user info. They come from Gamma's
//! client API, which takes the client's pre-shared API key instead of the user's token.

use std::collections::BTreeSet;
use std::time::Duration;

use anyhow::Context;
use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use domain::{Authority, UserId};
use reqwest::{RequestBuilder, StatusCode};
use serde::Deserialize;
use serde::de::DeserializeOwned;
use serde_json::Value;
use sha2::{Digest, Sha256};

use crate::db::accounts::GammaProfile;

const SCOPES: &str = "openid profile email";
const TIMEOUT: Duration = Duration::from_secs(10);

/// How to reach Gamma. The client ID and secret come from the client registered in Gamma, and
/// the redirect URI must be exactly one of the redirect URIs registered for it.
#[derive(Debug, Clone)]
pub struct Config {
    pub url: String,
    pub client_id: String,
    pub client_secret: String,
    pub redirect_uri: String,
    /// `<id>:<token>`, for the client API. Without it, groups and authorities are unknown.
    pub api_key: Option<String>,
}

/// Gamma could not be reached, or did not answer as expected. The message may hold Gamma's
/// reason, such as an expired code, and none of our secrets.
#[derive(Debug, thiserror::Error)]
pub enum GammaError {
    #[error(transparent)]
    Http(#[from] reqwest::Error),
    #[error("Gamma answered {status} to {path}: {body}")]
    Status {
        status: StatusCode,
        path: &'static str,
        body: String,
    },
    #[error("Gamma's answer has no {0}")]
    Missing(&'static str),
}

/// A group the user is in, such as one year's committee, and their post there.
#[derive(Debug, Clone)]
pub struct Membership {
    pub group: String,
    /// What the group is one year of, such as `digIT`. Events are organized as the super group.
    pub super_group: String,
    pub post: String,
}

#[derive(Debug, Clone)]
pub struct Gamma {
    config: Config,
    authorize_url: reqwest::Url,
    http: reqwest::Client,
}

impl Gamma {
    pub fn new(config: Config) -> anyhow::Result<Self> {
        let authorize_url = reqwest::Url::parse(&format!("{}/oauth2/authorize", config.url))
            .context("GAMMA_URL is not a valid URL")?;
        Ok(Self {
            config,
            authorize_url,
            http: reqwest::Client::builder().timeout(TIMEOUT).build()?,
        })
    }

    /// The address to send the browser to, so the user can log in at Gamma.
    pub fn authorize_url(&self, state: &str, verifier: &str) -> String {
        let challenge = URL_SAFE_NO_PAD.encode(Sha256::digest(verifier.as_bytes()));
        let mut url = self.authorize_url.clone();
        url.query_pairs_mut()
            .append_pair("response_type", "code")
            .append_pair("client_id", &self.config.client_id)
            .append_pair("redirect_uri", &self.config.redirect_uri)
            .append_pair("scope", SCOPES)
            .append_pair("state", state)
            .append_pair("code_challenge", &challenge)
            .append_pair("code_challenge_method", "S256");
        url.into()
    }

    /// Exchanges the code Gamma sent back for an access token, and asks Gamma who it belongs to.
    ///
    /// The client authenticates with HTTP Basic, both parts form-encoded first (RFC 6749 section
    /// 2.3.1).
    pub async fn fetch_profile(
        &self,
        code: &str,
        verifier: &str,
    ) -> Result<GammaProfile, GammaError> {
        #[derive(Deserialize)]
        struct Token {
            access_token: String,
        }
        let token: Token = send(
            self.http
                .post(format!("{}/oauth2/token", self.config.url))
                .basic_auth(
                    form_encode(&self.config.client_id),
                    Some(form_encode(&self.config.client_secret)),
                )
                .form(&[
                    ("grant_type", "authorization_code"),
                    ("code", code),
                    ("redirect_uri", &self.config.redirect_uri),
                    ("code_verifier", verifier),
                ]),
            "/oauth2/token",
        )
        .await?
        .ok_or(GammaError::Missing("access token"))?;
        let info: Value = send(
            self.http
                .get(format!("{}/oauth2/userinfo", self.config.url))
                .bearer_auth(token.access_token),
            "/oauth2/userinfo",
        )
        .await?
        .ok_or(GammaError::Missing("user info"))?;
        profile(&info)
    }

    /// The groups the user is in, `None` without an API key. Gamma answers 404 both for unknown
    /// users and for users who have not approved this client, and they are in no groups.
    pub async fn fetch_groups(&self, user: &UserId) -> Result<Option<Vec<Membership>>, GammaError> {
        #[derive(Deserialize)]
        #[serde(rename_all = "camelCase")]
        struct GammaGroup {
            pretty_name: String,
            super_group: Named,
            post: Post,
        }
        #[derive(Deserialize)]
        #[serde(rename_all = "camelCase")]
        struct Named {
            pretty_name: String,
        }
        #[derive(Deserialize)]
        #[serde(rename_all = "camelCase")]
        struct Post {
            sv_name: String,
        }
        let Some(request) = self.client_api(&format!("groups/for/{}", user.0)) else {
            return Ok(None);
        };
        let groups: Vec<GammaGroup> = send(request, "/api/client/v1/groups/for")
            .await?
            .unwrap_or_default();
        Ok(Some(
            groups
                .into_iter()
                .map(|group| Membership {
                    group: group.pretty_name,
                    super_group: group.super_group.pretty_name,
                    post: group.post.sv_name,
                })
                .collect(),
        ))
    }

    /// The authorities the user has on this client, leaving out any we don't know. `None`
    /// without an API key, and none for a user Gamma does not know as one who approved the
    /// client.
    pub async fn fetch_authorities(
        &self,
        user: &UserId,
    ) -> Result<Option<BTreeSet<Authority>>, GammaError> {
        let Some(request) = self.client_api(&format!("authorities/for/{}", user.0)) else {
            return Ok(None);
        };
        let names: Vec<String> = send(request, "/api/client/v1/authorities/for")
            .await?
            .unwrap_or_default();
        Ok(Some(
            names
                .iter()
                .filter_map(|name| match name.as_str() {
                    "admin" => Some(Authority::Admin),
                    "organizer" => Some(Authority::Organizer),
                    _ => None,
                })
                .collect(),
        ))
    }

    fn client_api(&self, path: &str) -> Option<RequestBuilder> {
        let key = self.config.api_key.as_ref()?;
        Some(
            self.http
                .get(format!("{}/api/client/v1/{path}", self.config.url))
                .header("Authorization", format!("pre-shared {key}")),
        )
    }
}

/// Whether the user can be in Gamma: Gamma's user IDs are UUIDs, and the dev users' are not.
pub fn is_gamma_id(user: &UserId) -> bool {
    uuid::Uuid::parse_str(&user.0).is_ok()
}

/// The names the user organizes events as: their super groups, each once.
pub fn super_groups(groups: &[Membership]) -> Vec<String> {
    let names: BTreeSet<&str> = groups
        .iter()
        .map(|group| group.super_group.as_str())
        .collect();
    names.into_iter().map(str::to_owned).collect()
}

/// Sends the request and reads its JSON answer, `None` if Gamma answers 404.
async fn send<T: DeserializeOwned>(
    request: RequestBuilder,
    path: &'static str,
) -> Result<Option<T>, GammaError> {
    let response = request.header("Accept", "application/json").send().await?;
    match response.status() {
        StatusCode::OK => Ok(Some(response.json().await?)),
        StatusCode::NOT_FOUND => Ok(None),
        status => Err(GammaError::Status {
            status,
            path,
            body: response.text().await.unwrap_or_default(),
        }),
    }
}

/// Gamma's `name` claim also holds the nickname (`First 'nick' Last`), so the full name is made
/// from the given and family names, and `name` is only used if both are missing.
fn profile(info: &Value) -> Result<GammaProfile, GammaError> {
    let claim = |name: &str| {
        info.get(name)
            .and_then(Value::as_str)
            .map(str::trim)
            .filter(|value| !value.is_empty())
    };
    let first = |names: &[&str]| {
        names
            .iter()
            .find_map(|name| claim(name))
            .unwrap_or("Gamma user")
            .to_owned()
    };
    let id = claim("sub").ok_or(GammaError::Missing("sub"))?;
    let full_name = [claim("given_name"), claim("family_name")]
        .into_iter()
        .flatten()
        .collect::<Vec<_>>()
        .join(" ");
    Ok(GammaProfile {
        id: UserId(id.to_owned()),
        name: if full_name.is_empty() {
            first(&["name", "nickname", "cid"])
        } else {
            full_name
        },
        nick: first(&["nickname", "cid", "name"]),
        cid: claim("cid").map(str::to_lowercase),
        email: claim("email").map(str::to_owned),
        picture_url: claim("picture").map(str::to_owned),
    })
}

fn form_encode(value: &str) -> String {
    form_urlencoded::byte_serialize(value.as_bytes()).collect()
}

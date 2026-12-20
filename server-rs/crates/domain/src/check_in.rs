//! Checking guests in at the door.

use base64::Engine;
use base64::engine::general_purpose::URL_SAFE_NO_PAD;
use chrono::{DateTime, TimeDelta, Utc};

/// What happened when someone was checked in.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum CheckIn {
    /// The guest has a spot and is now checked in.
    CheckedIn,
    /// The guest has a spot, but was checked in before.
    AlreadyCheckedIn,
    /// The guest has signed up, but is still in the queue.
    Queued,
    /// The guest has not signed up for the event.
    NotSignedUp,
}

/// The contents of the personal QR code in the Chalmers Studentkår app: a JWT with the holder's
/// Chalmers ID (`cid`) and when it expires (`exp`), about a minute ahead.
///
/// It is signed with HS256 by a secret only the kår has, so the signature cannot be checked and
/// anyone can make a code with any contents. A code therefore only says who someone claims to be:
/// whether they get in is decided by the event's sign-ups, and the person at the door compares the
/// name the scanner shows. Nothing else in the code is read.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct KarappCode {
    /// In lower case, as users' Chalmers IDs are stored.
    pub cid: String,
    pub expires_at: DateTime<Utc>,
}

impl KarappCode {
    /// Room for the server's clock and the kår's to differ a little.
    const LEEWAY: TimeDelta = TimeDelta::seconds(10);

    /// Reads the text of a scanned QR code, or `None` if it is not a kårapp code.
    #[must_use]
    pub fn parse(text: &str) -> Option<Self> {
        let mut parts = text.trim().split('.');
        let (Some(_), Some(payload), Some(_), None) =
            (parts.next(), parts.next(), parts.next(), parts.next())
        else {
            return None;
        };
        let payload = URL_SAFE_NO_PAD.decode(payload.trim_end_matches('=')).ok()?;
        let claims: serde_json::Value = serde_json::from_slice(&payload).ok()?;
        let cid = match &claims["cid"] {
            serde_json::Value::String(cid) => cid.clone(),
            serde_json::Value::Number(cid) => cid.to_string(),
            _ => return None,
        };
        let cid = cid.trim().to_lowercase();
        if cid.is_empty() {
            return None;
        }
        let expires_at = DateTime::from_timestamp(claims["exp"].as_i64()?, 0)?;
        Some(Self { cid, expires_at })
    }

    #[must_use]
    pub fn is_expired_at(&self, now: DateTime<Utc>) -> bool {
        now > self.expires_at + Self::LEEWAY
    }
}

//! Event banners: the image files, kept in their own table so listing events never reads them.
//!
//! A banner's ID stands for the same bytes for as long as it exists. A new image gets a new ID,
//! so the web app can cache a banner by its URL and still see the new one after a replacement.

use sqlx::PgConnection;

/// The most bytes a banner can have.
pub const MAX_BYTES: usize = 2 * 1024 * 1024;

/// An image that can be a banner.
#[derive(Debug)]
pub struct Banner {
    pub content_type: &'static str,
    pub data: Vec<u8>,
}

/// Why a file cannot be a banner.
#[derive(Debug, Clone, Copy, PartialEq, Eq, thiserror::Error)]
pub enum BannerError {
    #[error("A banner can be at most 2 MB")]
    TooLarge,
    #[error("A banner must be a JPEG, PNG or WebP image")]
    NotAnImage,
}

impl Banner {
    /// Checks the size and reads the type from the bytes themselves, so a file cannot claim to
    /// be something it is not.
    pub fn new(data: Vec<u8>) -> Result<Self, BannerError> {
        if data.len() > MAX_BYTES {
            return Err(BannerError::TooLarge);
        }
        let content_type = if data.starts_with(&[0xFF, 0xD8, 0xFF]) {
            "image/jpeg"
        } else if data.starts_with(&[0x89, b'P', b'N', b'G', b'\r', b'\n', 0x1A, b'\n']) {
            "image/png"
        } else if data.starts_with(b"RIFF") && data.get(8..12) == Some(b"WEBP") {
            "image/webp"
        } else {
            return Err(BannerError::NotAnImage);
        };
        Ok(Self { content_type, data })
    }
}

/// Stores the banner under a new ID and returns it. Do it before saving the event that uses it,
/// since the event's banner ID refers to the row.
pub async fn insert(conn: &mut PgConnection, banner: &Banner) -> sqlx::Result<String> {
    let id = uuid::Uuid::new_v4().to_string();
    sqlx::query("insert into event_banners (id, content_type, data) values ($1, $2, $3)")
        .bind(&id)
        .bind(banner.content_type)
        .bind(&banner.data)
        .execute(conn)
        .await?;
    Ok(id)
}

/// The content type and bytes of the banner, if there is one with the ID.
pub async fn find(conn: &mut PgConnection, id: &str) -> sqlx::Result<Option<(String, Vec<u8>)>> {
    sqlx::query_as("select content_type, data from event_banners where id = $1")
        .bind(id)
        .fetch_optional(conn)
        .await
}

/// Removes the banner, once no event refers to it any more.
pub async fn delete(conn: &mut PgConnection, id: &str) -> sqlx::Result<()> {
    sqlx::query("delete from event_banners where id = $1")
        .bind(id)
        .execute(conn)
        .await?;
    Ok(())
}

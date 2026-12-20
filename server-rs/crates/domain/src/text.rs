//! Checks for text values.

use crate::{Error, Result};

/// The value without surrounding whitespace, which is what should be stored. A blank value is
/// rejected with `field` naming it.
pub fn required(value: &str, field: &'static str) -> Result<String> {
    let value = value.trim();
    if value.is_empty() {
        return Err(Error::Blank(field));
    }
    Ok(value.to_owned())
}

/// Like [`required`], and also rejects a value longer than `max` characters.
pub fn required_up_to(value: &str, field: &'static str, max: usize) -> Result<String> {
    let value = required(value, field)?;
    if value.chars().count() > max {
        return Err(Error::TooLong { field, max });
    }
    Ok(value)
}

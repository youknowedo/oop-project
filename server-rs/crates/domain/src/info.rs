//! What an event tells its guests beyond its name, times and spots.

use crate::{Error, Result, text};

/// What kind of event it is, so users can tell them apart and filter on it.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum Category {
    /// A formal dinner with songs.
    Sittning,
    /// Pubs and hanging out.
    Pub,
    /// Studying and everyday student life.
    StudyLife,
}

impl Category {
    /// The name shown to users.
    #[must_use]
    pub fn label(self) -> &'static str {
        match self {
            Self::Sittning => "Sittning",
            Self::Pub => "Pub & häng",
            Self::StudyLife => "Studieliv",
        }
    }
}

/// What an event tells its guests apart from the name, description, times and spots. None of it
/// affects signing up.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EventInfo {
    pub summary: String,
    pub category: Category,
    pub location: String,
    /// The label guests see. When it is the name of a group in Gamma, the group's members can
    /// manage the event.
    pub organizer: String,
    /// In whole kronor: 0 for a free event, `None` while it is not decided. With ticket options
    /// it is the lowest of their prices.
    pub price: Option<u32>,
    pub dress_code: String,
    pub includes_food: bool,
    pub payment_instructions: Option<String>,
    /// Only digits, so the site can link guests straight into Swish with the amount and message
    /// filled in.
    pub swish_number: Option<String>,
}

impl EventInfo {
    /// The info without surrounding whitespace, blank optional values as `None`, and the Swish
    /// number as digits only (spaces, dashes and a leading plus are dropped).
    pub(crate) fn normalized(self) -> Result<Self> {
        Ok(Self {
            summary: text::required(&self.summary, "Summary")?,
            location: text::required(&self.location, "Location")?,
            organizer: text::required(&self.organizer, "Organizer")?,
            dress_code: self.dress_code.trim().to_owned(),
            payment_instructions: self
                .payment_instructions
                .filter(|instructions| !instructions.trim().is_empty()),
            swish_number: self
                .swish_number
                .as_deref()
                .map(swish_digits)
                .transpose()?
                .flatten(),
            ..self
        })
    }
}

fn swish_digits(value: &str) -> Result<Option<String>> {
    let digits: String = value
        .chars()
        .filter(|c| !c.is_whitespace() && *c != '-')
        .collect();
    if digits.is_empty() {
        return Ok(None);
    }
    let digits = digits.strip_prefix('+').unwrap_or(&digits);
    if !(7..=15).contains(&digits.len()) || !digits.bytes().all(|b| b.is_ascii_digit()) {
        return Err(Error::InvalidSwishNumber);
    }
    Ok(Some(digits.to_owned()))
}

//! Swedish wall-clock times in JSON, as `2026-12-24T18:00` or with seconds, `2026-12-24T18:00:30`.
//!
//! The web app sends and expects the shorter form when the seconds are zero, which is what an
//! HTML `datetime-local` input produces. Use with `#[serde(with = "wall_time")]`, or
//! `wall_time::optional` for an `Option`.

use chrono::{NaiveDateTime, Timelike};
use serde::{Deserialize, Deserializer, Serialize, Serializer, de};

const SHORT: &str = "%Y-%m-%dT%H:%M";
const LONG: &str = "%Y-%m-%dT%H:%M:%S";

pub fn serialize<S: Serializer>(time: &NaiveDateTime, serializer: S) -> Result<S::Ok, S::Error> {
    let format = if time.second() == 0 && time.nanosecond() == 0 {
        SHORT
    } else {
        LONG
    };
    time.format(format).to_string().serialize(serializer)
}

pub fn deserialize<'de, D: Deserializer<'de>>(deserializer: D) -> Result<NaiveDateTime, D::Error> {
    let text = String::deserialize(deserializer)?;
    NaiveDateTime::parse_from_str(&text, LONG)
        .or_else(|_| NaiveDateTime::parse_from_str(&text, SHORT))
        .map_err(|_| de::Error::custom(format!("{text:?} is not a time like 2026-12-24T18:00")))
}

/// The same for an optional time, where `null` and a missing field are `None`.
pub mod optional {
    use super::{NaiveDateTime, Serializer};
    use serde::{Deserialize, Deserializer};

    #[expect(clippy::ref_option, reason = "the signature `serde(with)` calls")]
    pub fn serialize<S: Serializer>(
        time: &Option<NaiveDateTime>,
        serializer: S,
    ) -> Result<S::Ok, S::Error> {
        match time {
            Some(time) => super::serialize(time, serializer),
            None => serializer.serialize_none(),
        }
    }

    pub fn deserialize<'de, D: Deserializer<'de>>(
        deserializer: D,
    ) -> Result<Option<NaiveDateTime>, D::Error> {
        #[derive(Deserialize)]
        struct Wrapped(#[serde(with = "super")] NaiveDateTime);
        Ok(Option::<Wrapped>::deserialize(deserializer)?.map(|wrapped| wrapped.0))
    }
}

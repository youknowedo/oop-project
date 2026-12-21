//! The time, as the rules take it.

use domain::DateTime;

/// The current Swedish wall-clock time, which is how the events' times are stored and compared.
pub fn now() -> DateTime {
    chrono::Utc::now()
        .with_timezone(&chrono_tz::Europe::Stockholm)
        .naive_local()
}

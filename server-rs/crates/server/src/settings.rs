//! Settings from environment variables.

use anyhow::Context;

/// The server's settings. Each field documents its environment variable and default.
pub struct Settings {
    /// `PORT`, default 8080.
    pub port: u16,
    /// `DATABASE_URL`, default a local database `oop` with user and password `postgres`.
    pub database_url: String,
    /// `DATABASE_MAX_CONNECTIONS`, default 10. Requests wait for a free connection beyond that.
    pub database_max_connections: u32,
}

impl Settings {
    /// Reads the settings, and fails with the variable's name when one cannot be parsed.
    pub fn from_env() -> anyhow::Result<Self> {
        Ok(Self {
            port: parsed("PORT", 8080)?,
            database_url: var("DATABASE_URL")
                .unwrap_or_else(|| "postgres://postgres:postgres@localhost:5432/oop".into()),
            database_max_connections: parsed("DATABASE_MAX_CONNECTIONS", 10)?,
        })
    }
}

/// The variable's value, treating an empty one as unset.
fn var(name: &str) -> Option<String> {
    std::env::var(name)
        .ok()
        .filter(|value| !value.trim().is_empty())
}

fn parsed<T: std::str::FromStr>(name: &str, default: T) -> anyhow::Result<T>
where
    T::Err: std::error::Error + Send + Sync + 'static,
{
    var(name).map_or(Ok(default), |value| {
        value
            .trim()
            .parse()
            .with_context(|| format!("{name} is not valid: {value:?}"))
    })
}

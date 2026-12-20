//! Settings, from command-line flags or environment variables.

/// The server's settings.
#[derive(clap::Args)]
pub struct Settings {
    /// The port to serve the API on.
    #[arg(long, env = "PORT", default_value_t = 8080, global = true)]
    pub port: u16,

    /// The PostgreSQL database, as a `postgres://` URL.
    #[arg(
        long,
        env = "DATABASE_URL",
        default_value = "postgres://postgres:postgres@localhost:5432/oop",
        global = true
    )]
    pub database_url: String,

    /// How many database connections to keep at most. Requests wait for a free one beyond that.
    #[arg(
        long,
        env = "DATABASE_MAX_CONNECTIONS",
        default_value_t = 10,
        global = true
    )]
    pub database_max_connections: u32,
}

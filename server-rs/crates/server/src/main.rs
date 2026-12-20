//! The commit API server.
//!
//! Run without arguments to apply any new migrations and serve the API. The other commands are
//! for deployment:
//!
//! - `migrate` applies new migrations and exits.
//! - `adopt` takes over a database that the Java server's Flyway has migrated, once, before the
//!   first start. See [`db::adopt`].

mod api;
mod db;
mod settings;

use anyhow::{Context, bail};
use settings::Settings;
use tokio::net::TcpListener;
use tracing_subscriber::EnvFilter;

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| EnvFilter::new("info,sqlx::postgres::notice=warn")),
        )
        .init();

    let settings = Settings::from_env()?;
    let command = std::env::args().nth(1);
    let pool = db::connect(&settings).await?;

    match command.as_deref() {
        None | Some("serve") => {
            db::migrate(&pool).await?;
            serve(&settings, pool).await
        }
        Some("migrate") => db::migrate(&pool).await,
        Some("adopt") => db::adopt(&pool).await,
        Some(other) => bail!("Unknown command {other:?}. Use serve, migrate or adopt"),
    }
}

/// Serves the API until the process gets Ctrl-C or SIGTERM, then lets running requests finish.
async fn serve(settings: &Settings, pool: sqlx::PgPool) -> anyhow::Result<()> {
    let listener = TcpListener::bind(("0.0.0.0", settings.port))
        .await
        .with_context(|| format!("Could not listen on port {}", settings.port))?;
    tracing::info!("Listening on port {}", settings.port);
    axum::serve(listener, api::router(pool))
        .with_graceful_shutdown(shutdown_signal())
        .await?;
    Ok(())
}

async fn shutdown_signal() {
    let ctrl_c = async {
        tokio::signal::ctrl_c()
            .await
            .expect("Ctrl-C handler can be installed");
    };
    #[cfg(unix)]
    let terminate = async {
        tokio::signal::unix::signal(tokio::signal::unix::SignalKind::terminate())
            .expect("SIGTERM handler can be installed")
            .recv()
            .await;
    };
    #[cfg(not(unix))]
    let terminate = std::future::pending::<()>();

    tokio::select! {
        () = ctrl_c => {},
        () = terminate => {},
    }
    tracing::info!("Shutting down");
}

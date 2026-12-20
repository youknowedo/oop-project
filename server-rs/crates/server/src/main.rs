//! The commit API server.

mod api;
mod db;
mod settings;

use anyhow::Context;
use clap::{Parser, Subcommand};
use settings::Settings;
use tokio::net::TcpListener;
use tracing_subscriber::EnvFilter;

/// The commit API server. Every option can also be set with the environment variable in its help.
#[derive(Parser)]
#[command(version)]
struct Cli {
    #[command(subcommand)]
    command: Option<Command>,

    #[command(flatten)]
    settings: Settings,
}

#[derive(Subcommand)]
enum Command {
    /// Apply new migrations, then serve the API. The default.
    Serve,
    /// Apply new migrations and exit.
    Migrate,
    /// Take over a database the Java server's Flyway has migrated. Run once, before the first
    /// start.
    Adopt,
}

#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| EnvFilter::new("info,sqlx::postgres::notice=warn")),
        )
        .init();

    let Cli { command, settings } = Cli::parse();
    let pool = db::connect(&settings).await?;

    match command.unwrap_or(Command::Serve) {
        Command::Serve => {
            db::migrate(&pool).await?;
            serve(&settings, pool).await
        }
        Command::Migrate => db::migrate(&pool).await,
        Command::Adopt => db::adopt(&pool).await,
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

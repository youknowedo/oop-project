//! The commit API server.

mod api;
mod db;

use anyhow::Context;
use sqlx::PgPool;
use tokio::net::TcpListener;
use tracing_subscriber::EnvFilter;

/// Brings the database up to date, then serves the API until the process gets Ctrl-C or SIGTERM,
/// letting running requests finish.
///
/// Reads `DATABASE_URL`, default a local database `oop` with user and password `postgres`, and
/// `PORT`, default 8080.
#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| EnvFilter::new("info,sqlx::postgres::notice=warn")),
        )
        .init();

    let database_url = std::env::var("DATABASE_URL")
        .unwrap_or_else(|_| "postgres://postgres:postgres@localhost:5432/oop".into());
    let port: u16 = std::env::var("PORT")
        .map_or(Ok(8080), |port| port.parse())
        .context("PORT is not a valid port")?;

    let pool = PgPool::connect(&database_url)
        .await
        .context("Could not connect to the database")?;
    db::migrate(&pool).await?;

    let listener = TcpListener::bind(("0.0.0.0", port))
        .await
        .with_context(|| format!("Could not listen on port {port}"))?;
    tracing::info!("Listening on port {port}");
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

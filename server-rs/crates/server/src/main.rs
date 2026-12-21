//! The commit API server.

mod api;
mod clock;
mod db;
mod gamma;
mod mail;
mod notify;
mod worker;

use anyhow::Context;
use api::AppState;
use gamma::Gamma;
use mail::Mailer;
use sqlx::PgPool;
use tokio::net::TcpListener;
use tokio::sync::watch;
use tracing_subscriber::EnvFilter;
use worker::Worker;

/// Brings the database up to date, then serves the API until the process gets Ctrl-C or SIGTERM,
/// letting running requests finish.
///
/// Reads these environment variables, where a blank one counts as unset:
///
/// - `DATABASE_URL`, default a local database `oop` with user and password `postgres`.
/// - `PORT`, default 8080.
/// - `WEB_ORIGIN`, where the browser lands after logging in, default `http://localhost:5173`.
/// - `DEV_LOGIN`, `true` to let anyone log in as a dev user without a password. Off by default.
/// - `GAMMA_CLIENT_ID` and `GAMMA_CLIENT_SECRET`, from the client registered in Gamma. Gamma
///   login is off unless both are set.
/// - `GAMMA_REDIRECT_URI`, one of the client's redirect URIs in Gamma, default
///   `http://localhost:8080/api/login/gamma/callback`.
/// - `GAMMA_URL`, default `https://auth.chalmers.it`.
/// - `GAMMA_API_KEY`, `<id>:<token>` for Gamma's client API, which tells users' groups and
///   authorities. Without it they are kept as they are stored.
/// - `SMTP_HOST`, `SMTP_FROM`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD` (or
///   `SMTP_APP_PASSWORD`) and `SMTP_STARTTLS`, see [`mail::Config::from_env`]. Notifications are
///   mailed only when `SMTP_HOST` is set, and dropped otherwise.
/// - `DEV_STUDENT_EMAIL`, with dev login on, where mails to the dev user `student` go.
#[tokio::main]
async fn main() -> anyhow::Result<()> {
    tracing_subscriber::fmt()
        .with_env_filter(
            EnvFilter::try_from_default_env()
                .unwrap_or_else(|_| EnvFilter::new("info,sqlx::postgres::notice=warn")),
        )
        .init();

    let database_url = env("DATABASE_URL")
        .unwrap_or_else(|| "postgres://postgres:postgres@localhost:5432/oop".into());
    let port: u16 = env("PORT")
        .map_or(Ok(8080), |port| port.parse())
        .context("PORT is not a valid port")?;
    let web_origin = env("WEB_ORIGIN").unwrap_or_else(|| "http://localhost:5173".into());
    let dev_login = env("DEV_LOGIN").is_some_and(|value| value.eq_ignore_ascii_case("true"));
    let gamma = if let (Some(client_id), Some(client_secret)) =
        (env("GAMMA_CLIENT_ID"), env("GAMMA_CLIENT_SECRET"))
    {
        Some(Gamma::new(gamma::Config {
            url: env("GAMMA_URL").unwrap_or_else(|| "https://auth.chalmers.it".into()),
            client_id,
            client_secret,
            redirect_uri: env("GAMMA_REDIRECT_URI")
                .unwrap_or_else(|| "http://localhost:8080/api/login/gamma/callback".into()),
            api_key: env("GAMMA_API_KEY"),
        })?)
    } else {
        tracing::info!("Gamma login is off: set GAMMA_CLIENT_ID and GAMMA_CLIENT_SECRET");
        None
    };

    let pool = PgPool::connect(&database_url)
        .await
        .context("Could not connect to the database")?;
    db::migrate(&pool).await?;
    api::prepare_dev_users(&pool, dev_login)
        .await
        .context("Could not prepare the dev users")?;
    if dev_login {
        tracing::warn!("Dev login is on: anyone can log in as a dev user");
    }

    let mailer = mail::Config::from_env(env)?
        .map(Mailer::new)
        .transpose()
        .context("Could not set up the mail server connection")?;
    if mailer.is_none() {
        tracing::info!("Mail is off: set SMTP_HOST and SMTP_FROM");
    }
    let (stop_worker, shutdown) = watch::channel(false);
    let worker = tokio::spawn(
        Worker {
            pool: pool.clone(),
            mailer,
            dev_student_email: env("DEV_STUDENT_EMAIL").filter(|_| dev_login),
        }
        .run(shutdown),
    );

    let listener = TcpListener::bind(("0.0.0.0", port))
        .await
        .with_context(|| format!("Could not listen on port {port}"))?;
    tracing::info!("Listening on port {port}");
    let state = AppState {
        pool,
        gamma,
        web_origin,
    };
    axum::serve(listener, api::router(state, dev_login))
        .with_graceful_shutdown(shutdown_signal())
        .await?;
    stop_worker.send_replace(true);
    worker.await.context("The notification worker panicked")?;
    Ok(())
}

/// The environment variable, `None` if it is unset or blank.
fn env(name: &str) -> Option<String> {
    std::env::var(name)
        .ok()
        .filter(|value| !value.trim().is_empty())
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

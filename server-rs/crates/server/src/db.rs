//! The connection pool and the migrations.
//!
//! The migrations in `server-rs/migrations` are embedded in the binary. Add one with
//! `sqlx migrate add <description>` from `server-rs`. The first 31 are copies of the Java
//! server's Flyway migrations, with the same versions and contents, so a database Flyway has
//! migrated can be adopted.

use std::collections::BTreeSet;
use std::time::Duration;

use anyhow::{Context, bail};
use sqlx::PgPool;
use sqlx::migrate::Migrator;
use sqlx::postgres::PgPoolOptions;

use crate::settings::Settings;

static MIGRATOR: Migrator = sqlx::migrate!("../../migrations");

/// Opens the pool and checks that the database answers.
pub async fn connect(settings: &Settings) -> anyhow::Result<PgPool> {
    PgPoolOptions::new()
        .max_connections(settings.database_max_connections)
        .acquire_timeout(Duration::from_secs(5))
        .connect(&settings.database_url)
        .await
        .context("Could not connect to the database")
}

/// Applies the migrations the database has not run yet, in version order.
///
/// A migration older than the newest applied one still runs, since branches merge in a different
/// order than their timestamps. A database that only the Java server's Flyway has migrated is
/// taken over first, see [`adopt_flyway`].
pub async fn migrate(pool: &PgPool) -> anyhow::Result<()> {
    if table_exists(pool, "flyway_schema_history").await? && sqlx_versions(pool).await?.is_empty() {
        adopt_flyway(pool).await?;
    }
    MIGRATOR
        .run(pool)
        .await
        .context("Could not apply the migrations")?;
    tracing::info!("The database is up to date");
    Ok(())
}

/// Records every migration as applied without running it, for a database Flyway has migrated.
///
/// Only does so when Flyway has applied exactly the migrations this binary has, all of them
/// successfully. Otherwise the schema might not be what the files say, so the server refuses to
/// start and says what differs. `flyway_schema_history` is left alone, so the Java server can
/// still start against the database.
async fn adopt_flyway(pool: &PgPool) -> anyhow::Result<()> {
    let failed: Vec<String> = sqlx::query_scalar(
        "select version from flyway_schema_history where version is not null and not success",
    )
    .fetch_all(pool)
    .await?;
    if !failed.is_empty() {
        bail!("Flyway has failed migrations: {}", failed.join(", "));
    }

    let applied: Vec<String> = sqlx::query_scalar(
        "select version from flyway_schema_history where version is not null and success",
    )
    .fetch_all(pool)
    .await?;
    let applied = applied
        .iter()
        .map(|version| {
            version
                .parse::<i64>()
                .with_context(|| format!("Flyway version {version:?} is not a number"))
        })
        .collect::<anyhow::Result<BTreeSet<i64>>>()?;
    let files: BTreeSet<i64> = MIGRATOR.iter().map(|migration| migration.version).collect();

    let not_applied: Vec<_> = files.difference(&applied).collect();
    if !not_applied.is_empty() {
        bail!(
            "Flyway has not applied {not_applied:?}. Start the Java server once to apply them, \
             then start this one again"
        );
    }
    let unknown: Vec<_> = applied.difference(&files).collect();
    if !unknown.is_empty() {
        bail!("Flyway has applied {unknown:?}, which this server does not have");
    }

    MIGRATOR
        .skip(pool, None)
        .await
        .context("Could not record the Flyway migrations")?;
    tracing::info!(
        "Took over the database from Flyway: recorded {} migrations as applied",
        files.len()
    );
    Ok(())
}

async fn table_exists(pool: &PgPool, name: &str) -> sqlx::Result<bool> {
    sqlx::query_scalar("select to_regclass($1) is not null")
        .bind(name)
        .fetch_one(pool)
        .await
}

/// The versions in `_sqlx_migrations`, empty if the table does not exist.
async fn sqlx_versions(pool: &PgPool) -> anyhow::Result<BTreeSet<i64>> {
    if !table_exists(pool, "_sqlx_migrations").await? {
        return Ok(BTreeSet::new());
    }
    let versions: Vec<i64> = sqlx::query_scalar("select version from _sqlx_migrations")
        .fetch_all(pool)
        .await?;
    Ok(versions.into_iter().collect())
}

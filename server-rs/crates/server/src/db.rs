//! The connection pool and the migrations.
//!
//! The migrations are the SQL files the Java server's Flyway runs, read from where they are and
//! embedded in the binary. sqlx keeps track of them in `_sqlx_migrations`, where Flyway uses
//! `flyway_schema_history`.

use std::collections::BTreeSet;
use std::time::Duration;

use anyhow::{Context, bail};
use sqlx::PgPool;
use sqlx::migrate::Migrator;
use sqlx::postgres::PgPoolOptions;

use crate::settings::Settings;

/// Every migration, in version order. A version is the file name's number, so `001` to `019`
/// sort before the timestamped ones.
static MIGRATOR: Migrator = sqlx::migrate!("../../../server/src/main/resources/db/migration");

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
/// order than their timestamps. A database only Flyway has migrated is refused, since running
/// the migrations again would fail halfway: it has to be adopted first.
pub async fn migrate(pool: &PgPool) -> anyhow::Result<()> {
    if table_exists(pool, "flyway_schema_history").await? && sqlx_versions(pool).await?.is_empty() {
        bail!(
            "This database was migrated by the Java server's Flyway. \
             Run the server with the command `adopt` once, then start it again"
        );
    }
    MIGRATOR
        .run(pool)
        .await
        .context("Could not apply the migrations")?;
    tracing::info!("The database is up to date");
    Ok(())
}

/// Takes over a database that Flyway has migrated, by recording every migration as applied
/// without running it.
///
/// Only does so when Flyway has applied exactly the migrations this binary has, all of them
/// successfully. Otherwise the schema might not be what the files say, so it stops and says what
/// differs. Running it again after it succeeded changes nothing. `flyway_schema_history` is left
/// alone, so the Java server can still start against the database.
pub async fn adopt(pool: &PgPool) -> anyhow::Result<()> {
    if !table_exists(pool, "flyway_schema_history").await? {
        bail!("There is no Flyway history to adopt. A new database is migrated on start");
    }

    let files: BTreeSet<i64> = MIGRATOR.iter().map(|migration| migration.version).collect();
    let adopted = sqlx_versions(pool).await?;
    if !adopted.is_empty() {
        if files.is_subset(&adopted) {
            tracing::info!("The database is already adopted");
            return Ok(());
        }
        bail!("The database is partly adopted. Compare _sqlx_migrations with the migration files");
    }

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

    let not_applied: Vec<_> = files.difference(&applied).collect();
    if !not_applied.is_empty() {
        bail!(
            "Flyway has not applied {not_applied:?}. Start the Java server once to apply them, \
             then adopt"
        );
    }
    let unknown: Vec<_> = applied.difference(&files).collect();
    if !unknown.is_empty() {
        bail!("Flyway has applied {unknown:?}, which this server does not have");
    }

    MIGRATOR
        .skip(pool, None)
        .await
        .context("Could not record the migrations")?;
    tracing::info!(
        "Adopted the database: recorded {} migrations as applied",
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

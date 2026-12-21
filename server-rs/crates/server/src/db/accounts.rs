//! Users' accounts: the user the rules see, plus what the app stores about them as a person.

use std::collections::BTreeSet;

use chrono::{DateTime, Utc};
use domain::{Authority, EventId, User, UserId};
use sqlx::{AssertSqlSafe, PgConnection, PgExecutor};

use super::events;

/// The version of the privacy notice the web app shows. Raise it when the text changes in a way
/// that users must read again: everyone who accepted an older version is then asked at their next
/// visit.
pub const NOTICE_VERSION: i32 = 5;

/// A user and everything stored about them.
#[derive(Debug, Clone)]
pub struct Account {
    /// What decides what the user may do.
    pub user: User,
    pub name: String,
    pub nick: String,
    /// `None` for the dev users, and for Gamma users who have not logged in since it was added.
    pub email: Option<String>,
    /// The Chalmers ID in lower case, which the kårapp's QR code holds. `None` like the email.
    pub cid: Option<String>,
    pub picture_url: Option<String>,
    /// When the user last accepted the privacy notice, and which version.
    pub consented_at: Option<DateTime<Utc>>,
    pub notice_version: Option<i32>,
    /// When the user agreed to their food preferences being saved. Without it there are none.
    pub food_consented_at: Option<DateTime<Utc>>,
    pub food_preferences: BTreeSet<String>,
    /// Whether other users see the nick in the participant lists of events this user attends.
    pub shown_in_participant_lists: bool,
}

/// A change to an account that its rules refuse. The message is shown to users.
#[derive(Debug, Clone, Copy, PartialEq, Eq, thiserror::Error)]
pub enum AccountError {
    #[error("Food preferences need the user's consent")]
    NoFoodConsent,
}

/// What Gamma says about a user each time they log in. It is Gamma's to decide, so it replaces
/// what was stored.
#[derive(Debug, Clone)]
pub struct GammaProfile {
    pub id: UserId,
    pub name: String,
    pub nick: String,
    pub cid: Option<String>,
    pub email: Option<String>,
    pub picture_url: Option<String>,
}

impl Account {
    /// Whether the user has accepted the current version of the privacy notice.
    #[must_use]
    pub fn has_accepted_notice(&self) -> bool {
        self.notice_version
            .is_some_and(|version| version >= NOTICE_VERSION)
    }

    pub fn accept_notice(&mut self, now: DateTime<Utc>) {
        self.consented_at = Some(now);
        self.notice_version = Some(NOTICE_VERSION);
    }

    #[must_use]
    pub fn has_food_consent(&self) -> bool {
        self.food_consented_at.is_some()
    }

    /// Records that the user agrees to their food preferences being saved. Agreeing again keeps
    /// the first time.
    pub fn give_food_consent(&mut self, now: DateTime<Utc>) {
        self.food_consented_at.get_or_insert(now);
    }

    /// Takes the food consent back, which also removes the saved preferences.
    pub fn withdraw_food_consent(&mut self) {
        self.food_consented_at = None;
        self.food_preferences.clear();
    }

    /// Replaces the food preferences. Refused without the food consent, unless there are none.
    pub fn set_food_preferences(&mut self, preferences: Vec<String>) -> Result<(), AccountError> {
        if !preferences.is_empty() && !self.has_food_consent() {
            return Err(AccountError::NoFoodConsent);
        }
        self.food_preferences = preferences.into_iter().collect();
        Ok(())
    }

    /// Replaces the user's groups with the super groups Gamma says they are in now.
    pub fn set_groups(&mut self, groups: impl IntoIterator<Item = String>) {
        self.user.groups = groups
            .into_iter()
            .map(|group| group.trim().to_owned())
            .filter(|group| !group.is_empty())
            .collect();
    }

    fn set_gamma_profile(&mut self, profile: GammaProfile) {
        self.name = profile.name;
        self.nick = profile.nick;
        self.cid = profile.cid;
        self.email = profile.email;
        self.picture_url = profile.picture_url;
    }
}

#[derive(sqlx::FromRow)]
struct AccountRow {
    id: String,
    name: String,
    nick: String,
    email: Option<String>,
    cid: Option<String>,
    picture_url: Option<String>,
    consented_at: Option<DateTime<Utc>>,
    notice_version: Option<i32>,
    food_consented_at: Option<DateTime<Utc>>,
    show_in_participant_lists: bool,
    authorities: Vec<String>,
    groups: Vec<String>,
    food_preferences: Vec<String>,
}

impl From<AccountRow> for Account {
    fn from(row: AccountRow) -> Self {
        Self {
            user: User {
                id: UserId(row.id),
                authorities: row
                    .authorities
                    .iter()
                    .filter_map(|authority| match authority.as_str() {
                        "ADMIN" => Some(Authority::Admin),
                        "ORGANIZER" => Some(Authority::Organizer),
                        _ => None,
                    })
                    .collect(),
                groups: row.groups.into_iter().collect(),
            },
            name: row.name,
            nick: row.nick,
            email: row.email,
            cid: row.cid,
            picture_url: row.picture_url,
            consented_at: row.consented_at,
            notice_version: row.notice_version,
            food_consented_at: row.food_consented_at,
            food_preferences: row.food_preferences.into_iter().collect(),
            shown_in_participant_lists: row.show_in_participant_lists,
        }
    }
}

fn authority_names(authorities: &BTreeSet<Authority>) -> Vec<String> {
    authorities
        .iter()
        .map(|authority| match authority {
            Authority::Admin => "ADMIN".to_owned(),
            Authority::Organizer => "ORGANIZER".to_owned(),
        })
        .collect()
}

/// The columns of an [`AccountRow`], for a query on `users u`.
pub(super) const ACCOUNT_COLUMNS: &str = "u.id, u.name, u.nick, u.email, u.cid, u.picture_url, \
     u.consented_at, u.notice_version, u.food_consented_at, u.show_in_participant_lists, \
     array(select authority from user_authorities where user_id = u.id order by authority) \
         as authorities, \
     array(select group_name from user_groups where user_id = u.id order by group_name) as groups, \
     array(select food_preference from user_food_preferences where user_id = u.id \
         order by food_preference) as food_preferences";

/// Runs a query that selects [`ACCOUNT_COLUMNS`] and takes one parameter. The query is built from
/// constants of this module only.
pub(super) async fn fetch_optional(
    executor: impl PgExecutor<'_>,
    query: String,
    bind: &str,
) -> sqlx::Result<Option<Account>> {
    let row: Option<AccountRow> = sqlx::query_as(AssertSqlSafe(query))
        .bind(bind)
        .fetch_optional(executor)
        .await?;
    Ok(row.map(Account::from))
}

pub async fn find(executor: impl PgExecutor<'_>, id: &UserId) -> sqlx::Result<Option<Account>> {
    let query = format!("select {ACCOUNT_COLUMNS} from users u where u.id = $1");
    fetch_optional(executor, query, &id.0).await
}

/// Loads the account and locks it until the transaction ends, so changes to one account are made
/// one at a time.
pub async fn lock(conn: &mut PgConnection, id: &UserId) -> sqlx::Result<Option<Account>> {
    let query = format!("select {ACCOUNT_COLUMNS} from users u where u.id = $1 for update of u");
    fetch_optional(conn, query, &id.0).await
}

/// Saves everything about the account, which must be stored already.
pub async fn save(conn: &mut PgConnection, account: &Account) -> sqlx::Result<()> {
    let id = &account.user.id.0;
    sqlx::query(
        "update users set name = $2, nick = $3, email = $4, cid = $5, picture_url = $6, \
         consented_at = $7, notice_version = $8, food_consented_at = $9, \
         show_in_participant_lists = $10 where id = $1",
    )
    .bind(id)
    .bind(&account.name)
    .bind(&account.nick)
    .bind(&account.email)
    .bind(&account.cid)
    .bind(&account.picture_url)
    .bind(account.consented_at)
    .bind(account.notice_version)
    .bind(account.food_consented_at)
    .bind(account.shown_in_participant_lists)
    .execute(&mut *conn)
    .await?;

    let authorities = authority_names(&account.user.authorities);
    let groups: Vec<String> = account.user.groups.iter().cloned().collect();
    let preferences: Vec<String> = account.food_preferences.iter().cloned().collect();
    replace_values(conn, "user_authorities", "authority", id, &authorities).await?;
    replace_values(conn, "user_groups", "group_name", id, &groups).await?;
    replace_values(
        conn,
        "user_food_preferences",
        "food_preference",
        id,
        &preferences,
    )
    .await
}

/// Makes the user's rows in one of the tables of values hold exactly these values. The table and
/// column are names written in this module.
async fn replace_values(
    conn: &mut PgConnection,
    table: &str,
    column: &str,
    user: &str,
    values: &[String],
) -> sqlx::Result<()> {
    sqlx::query(AssertSqlSafe(format!(
        "delete from {table} where user_id = $1 and {column} <> all($2)"
    )))
    .bind(user)
    .bind(values)
    .execute(&mut *conn)
    .await?;
    sqlx::query(AssertSqlSafe(format!(
        "insert into {table} (user_id, {column}) select $1, unnest($2::text[]) \
         on conflict do nothing"
    )))
    .bind(user)
    .bind(values)
    .execute(&mut *conn)
    .await?;
    Ok(())
}

/// Stores the user with the authorities unless a user with the ID is stored. That one is left as
/// it is.
pub async fn add_if_missing(
    conn: &mut PgConnection,
    id: &str,
    name: &str,
    nick: &str,
    authorities: &BTreeSet<Authority>,
) -> sqlx::Result<()> {
    let added = sqlx::query(
        "insert into users (id, name, nick) values ($1, $2, $3) on conflict (id) do nothing",
    )
    .bind(id)
    .bind(name)
    .bind(nick)
    .execute(&mut *conn)
    .await?
    .rows_affected();
    if added == 1 {
        let authorities = authority_names(authorities);
        replace_values(conn, "user_authorities", "authority", id, &authorities).await?;
    }
    Ok(())
}

/// Stores the Gamma user if new and saves what Gamma says about them. Their groups and
/// authorities are replaced when Gamma could tell them, and kept otherwise.
pub async fn save_gamma_login(
    conn: &mut PgConnection,
    profile: GammaProfile,
    groups: Option<Vec<String>>,
    authorities: Option<BTreeSet<Authority>>,
) -> sqlx::Result<Account> {
    add_if_missing(
        conn,
        &profile.id.0,
        &profile.name,
        &profile.nick,
        &BTreeSet::new(),
    )
    .await?;
    let mut account = lock(conn, &profile.id)
        .await?
        .ok_or(sqlx::Error::RowNotFound)?;
    account.set_gamma_profile(profile);
    if let Some(groups) = groups {
        account.set_groups(groups);
    }
    if let Some(authorities) = authorities {
        account.user.authorities = authorities;
    }
    save(conn, &account).await?;
    Ok(account)
}

/// Deletes the user and everything that identifies them: their logins, preferences and
/// subscriptions, and through [`Event::forget`] their registrations and their access to events
/// (a freed spot goes to the next in the queue, who is not told). Events they created stay, without a creator,
/// since other people have signed up. Returns whether there was such a user.
///
/// The events are locked in ID order, so two deletions that share events cannot wait for each
/// other.
pub async fn delete(
    conn: &mut PgConnection,
    id: &UserId,
    now: domain::DateTime,
) -> sqlx::Result<bool> {
    if lock(conn, id).await?.is_none() {
        return Ok(false);
    }
    let event_ids: Vec<String> = sqlx::query_scalar(
        "select id from events e where poster_id = $1 \
         or exists (select 1 from event_organizers o where o.event_id = e.id and o.user_id = $1) \
         or exists (select 1 from registrations r where r.event_id = e.id and r.user_id = $1) \
         order by id",
    )
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;
    for event_id in event_ids {
        let Some(mut event) = events::lock(conn, &EventId(event_id), now).await? else {
            continue;
        };
        event.forget(id);
        events::save(conn, event.record()).await?;
    }
    for table in [
        "login_sessions",
        "user_authorities",
        "user_groups",
        "user_food_preferences",
        "notification_subscriptions",
        "notification_outbox",
    ] {
        sqlx::query(AssertSqlSafe(format!(
            "delete from {table} where user_id = $1"
        )))
        .bind(&id.0)
        .execute(&mut *conn)
        .await?;
    }
    sqlx::query("delete from users where id = $1")
        .bind(&id.0)
        .execute(&mut *conn)
        .await?;
    Ok(true)
}

/// One of the user's sign-ups that holds a spot or a place in a queue.
#[derive(Debug, sqlx::FromRow)]
pub struct OwnRegistration {
    pub event_id: String,
    pub event_name: String,
    /// `ATTENDING` or `QUEUED`.
    pub status: String,
    pub checked_in_at: Option<domain::DateTime>,
}

/// An event the user is stored as an organizer of.
#[derive(Debug, sqlx::FromRow)]
pub struct OrganizedEvent {
    pub event_id: String,
    pub event_name: String,
    /// Whether the user created it.
    pub creator: bool,
}

/// The user's sign-ups that hold a spot or a place in a queue, by the events' start.
pub async fn registrations(
    executor: impl PgExecutor<'_>,
    id: &UserId,
) -> sqlx::Result<Vec<OwnRegistration>> {
    sqlx::query_as(
        "select e.id as event_id, e.name as event_name, r.status, r.checked_in_at \
         from registrations r join events e on e.id = r.event_id \
         where r.user_id = $1 and r.status in ('ATTENDING', 'QUEUED') \
         order by e.start_date, e.id",
    )
    .bind(&id.0)
    .fetch_all(executor)
    .await
}

/// The events the user is stored as an organizer of, by name. Events they organize only through
/// a group are left out, since nothing about the user is stored with them.
pub async fn organized_events(
    executor: impl PgExecutor<'_>,
    id: &UserId,
) -> sqlx::Result<Vec<OrganizedEvent>> {
    sqlx::query_as(
        "select e.id as event_id, e.name as event_name, \
         coalesce(e.poster_id = $1, false) as creator \
         from events e where e.poster_id = $1 or exists \
             (select 1 from event_organizers o where o.event_id = e.id and o.user_id = $1) \
         order by e.name, e.id",
    )
    .bind(&id.0)
    .fetch_all(executor)
    .await
}

/// A user as the organizer pages show them, without anything private.
#[derive(Debug, sqlx::FromRow)]
pub struct Person {
    pub id: String,
    pub name: String,
    pub nick: String,
    /// Whether the user is in the group asked about, when the query was about one.
    pub in_group: bool,
}

/// The users with the IDs, and everyone who was in the group the last time their groups were
/// fetched from Gamma, by name.
pub async fn people(
    executor: impl PgExecutor<'_>,
    ids: &[&str],
    group: &str,
) -> sqlx::Result<Vec<Person>> {
    sqlx::query_as(
        "select u.id, u.name, u.nick, \
         exists (select 1 from user_groups g where g.user_id = u.id and g.group_name = $2) \
             as in_group \
         from users u where u.id = any($1) \
         or exists (select 1 from user_groups g where g.user_id = u.id and g.group_name = $2) \
         order by u.name, u.id",
    )
    .bind(ids)
    .bind(group)
    .fetch_all(executor)
    .await
}

/// Up to `limit` users who can organize events and whose name or nick contains the text, ignoring
/// case, by name. Percent, underscore and backslash in the text are matched as they are written.
pub async fn search_organizers(
    executor: impl PgExecutor<'_>,
    text: &str,
    limit: i64,
) -> sqlx::Result<Vec<Person>> {
    let escaped = text
        .trim()
        .to_lowercase()
        .replace('\\', "\\\\")
        .replace('%', "\\%")
        .replace('_', "\\_");
    sqlx::query_as(
        "select u.id, u.name, u.nick, false as in_group from users u \
         where (exists (select 1 from user_authorities a where a.user_id = u.id) \
                or exists (select 1 from user_groups g where g.user_id = u.id)) \
         and (lower(u.name) like $1 escape '\\' or lower(u.nick) like $1 escape '\\') \
         order by u.name, u.id limit $2",
    )
    .bind(format!("%{escaped}%"))
    .bind(limit)
    .fetch_all(executor)
    .await
}

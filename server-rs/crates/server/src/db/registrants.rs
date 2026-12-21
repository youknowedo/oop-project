//! What the sign-up routes need to know about the people who have signed up, which the rules in
//! `domain` do not hold: names, nicks, food preferences and Chalmers IDs.

use std::collections::HashMap;

use domain::{EventId, UserId};
use sqlx::PgExecutor;

/// A user as the sign-up lists show them.
#[derive(Debug, sqlx::FromRow)]
pub struct Registrant {
    pub id: String,
    pub name: String,
    pub nick: String,
    pub food_preferences: Vec<String>,
    /// Whether other users see the nick in the participant lists.
    pub shown_in_participant_lists: bool,
}

/// The users with the IDs, by ID. An ID that is not a user is left out.
pub async fn find_many(
    executor: impl PgExecutor<'_>,
    ids: &[&str],
) -> sqlx::Result<HashMap<String, Registrant>> {
    let registrants: Vec<Registrant> = sqlx::query_as(
        "select u.id, u.name, u.nick, u.show_in_participant_lists as shown_in_participant_lists, \
         array(select food_preference from user_food_preferences where user_id = u.id \
             order by food_preference) as food_preferences \
         from users u where u.id = any($1)",
    )
    .bind(ids)
    .fetch_all(executor)
    .await?;
    Ok(registrants
        .into_iter()
        .map(|registrant| (registrant.id.clone(), registrant))
        .collect())
}

/// The users with the Chalmers ID, which is stored in lower case.
pub async fn with_cid(executor: impl PgExecutor<'_>, cid: &str) -> sqlx::Result<Vec<UserId>> {
    let ids: Vec<String> = sqlx::query_scalar("select id from users where cid = $1 order by id")
        .bind(cid)
        .fetch_all(executor)
        .await?;
    Ok(ids.into_iter().map(UserId).collect())
}

/// The events where the user holds a spot or a place in the queue, by the events' start.
pub async fn events_of(executor: impl PgExecutor<'_>, user: &UserId) -> sqlx::Result<Vec<EventId>> {
    let ids: Vec<String> = sqlx::query_scalar(
        "select e.id from registrations r join events e on e.id = r.event_id \
         where r.user_id = $1 and r.status in ('ATTENDING', 'QUEUED') \
         order by e.start_date, e.id",
    )
    .bind(&user.0)
    .fetch_all(executor)
    .await?;
    Ok(ids.into_iter().map(EventId).collect())
}

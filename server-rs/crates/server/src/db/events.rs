//! Loading and saving whole events: the event with its organizers, ticket options, questions and
//! registrations, which [`Event`] changes together.
//!
//! A change to an event is made in one transaction: [`lock`] it, change it through [`Event`]'s
//! methods, and [`save`] its record. The lock makes changes to one event wait for each other, so
//! the rules always see what the last change saved.

use std::collections::HashMap;

use chrono::NaiveTime;
use domain::{
    Allocation, Answers, Category, DateTime, Event, EventId, EventInfo, EventRecord, PastOutcome,
    Question, QuestionId, QuestionKind, Registration, RegistrationId, RegistrationStatus,
    StoredStatus, TicketOption, TicketOptionId, User, UserId,
};
use sqlx::{PgConnection, PgExecutor, Postgres, QueryBuilder};

use super::banners;

#[derive(sqlx::FromRow)]
struct EventRow {
    id: String,
    poster_id: Option<String>,
    name: String,
    description: String,
    summary: String,
    category: String,
    location: String,
    organizer: String,
    price: Option<i32>,
    dress_code: String,
    includes_food: bool,
    payment_instructions: Option<String>,
    swish_number: Option<String>,
    start_date: DateTime,
    end_date: DateTime,
    signup_opens: Option<DateTime>,
    signup_deadline: DateTime,
    capacity: Option<i32>,
    status: String,
    allocation_strategy: String,
    new_tickets_announced: bool,
    banner_id: Option<String>,
}

#[derive(sqlx::FromRow)]
struct QuestionRow {
    id: i64,
    prompt: String,
    #[sqlx(rename = "type")]
    kind: String,
    required: bool,
    options: Vec<String>,
}

#[derive(sqlx::FromRow)]
struct RegistrationRow {
    id: i64,
    user_id: String,
    status: String,
    created_at: DateTime,
    cancelled_at: Option<DateTime>,
    priority: Option<i32>,
    ticket_option_id: Option<i64>,
    paid: bool,
    checked_in_at: Option<DateTime>,
}

/// Loads the event and locks it until the transaction ends. For a weighted event the queued
/// registrations get their users' weights as of `now`.
pub async fn lock(
    conn: &mut PgConnection,
    id: &EventId,
    now: DateTime,
) -> sqlx::Result<Option<Event>> {
    load(conn, id, now, true).await
}

/// The events whose sign-up is open and has not been announced to the subscribers yet.
///
/// This only narrows down which events to lock and ask; [`Event::claim_new_tickets_announcement`]
/// decides.
pub async fn open_unannounced(
    executor: impl PgExecutor<'_>,
    now: DateTime,
) -> sqlx::Result<Vec<EventId>> {
    let ids: Vec<String> = sqlx::query_scalar(
        "select id from events where not new_tickets_announced and status = 'PUBLISHED' \
         and (signup_opens is null or signup_opens <= $1) and signup_deadline > $1",
    )
    .bind(now)
    .fetch_all(executor)
    .await?;
    Ok(ids.into_iter().map(EventId).collect())
}

/// Loads the event without locking it, for reading. Use [`lock`] to change an event.
pub async fn find(
    conn: &mut PgConnection,
    id: &EventId,
    now: DateTime,
) -> sqlx::Result<Option<Event>> {
    load(conn, id, now, false).await
}

#[expect(
    clippy::too_many_lines,
    reason = "one query per part of the event, then putting them together"
)]
async fn load(
    conn: &mut PgConnection,
    id: &EventId,
    now: DateTime,
    for_update: bool,
) -> sqlx::Result<Option<Event>> {
    let query = if for_update {
        "select * from events where id = $1 for update"
    } else {
        "select * from events where id = $1"
    };
    let Some(row): Option<EventRow> = sqlx::query_as(query)
        .bind(&id.0)
        .fetch_optional(&mut *conn)
        .await?
    else {
        return Ok(None);
    };

    let organizers: Vec<String> =
        sqlx::query_scalar("select user_id from event_organizers where event_id = $1")
            .bind(&id.0)
            .fetch_all(&mut *conn)
            .await?;
    let ticket_options: Vec<(i64, String, i32)> = sqlx::query_as(
        "select id, name, price from ticket_options where event_id = $1 order by id",
    )
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;
    let questions: Vec<QuestionRow> = sqlx::query_as(
        "select id, prompt, type, required, \
         array(select label from signup_question_options o where o.question_id = q.id \
             order by position) as options \
         from signup_questions q where event_id = $1 order by position",
    )
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;
    let registrations: Vec<RegistrationRow> = sqlx::query_as(
        "select id, user_id, status, created_at, cancelled_at, priority, ticket_option_id, paid, \
         checked_in_at from registrations where event_id = $1 order by created_at, id",
    )
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;
    let answers: Vec<(i64, i64, String)> = sqlx::query_as(
        "select a.registration_id, a.question_id, a.value from signup_answers a \
         join registrations r on r.id = a.registration_id where r.event_id = $1",
    )
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;

    let questions = questions
        .into_iter()
        .map(question)
        .collect::<sqlx::Result<Vec<_>>>()?;
    let mut answers_by_registration = group_answers(answers, &questions);
    let mut registrations = registrations
        .into_iter()
        .map(|row| {
            let answers = answers_by_registration.remove(&row.id).unwrap_or_default();
            registration(row, answers)
        })
        .collect::<sqlx::Result<Vec<_>>>()?;

    let allocation = allocation(&row.allocation_strategy)?;
    if allocation == Allocation::Weighted {
        set_weights(conn, id, &mut registrations, now).await?;
    }

    Ok(Some(Event::from_record(EventRecord {
        id: EventId(row.id),
        poster: row.poster_id.map(UserId),
        organizers: organizers.into_iter().map(UserId).collect(),
        name: row.name,
        description: row.description,
        info: EventInfo {
            summary: row.summary,
            category: category(&row.category)?,
            location: row.location,
            organizer: row.organizer,
            price: row.price.map(unsigned).transpose()?,
            dress_code: row.dress_code,
            includes_food: row.includes_food,
            payment_instructions: row.payment_instructions,
            swish_number: row.swish_number,
        },
        start: row.start_date,
        end: row.end_date,
        signup_opens: row.signup_opens,
        signup_deadline: row.signup_deadline,
        capacity: row.capacity.map(unsigned).transpose()?,
        status: stored_status(&row.status)?,
        allocation,
        new_tickets_announced: row.new_tickets_announced,
        banner_id: row.banner_id,
        registrations,
        ticket_options: ticket_options
            .into_iter()
            .map(|(id, name, price)| {
                Ok(TicketOption {
                    id: Some(TicketOptionId(id)),
                    name,
                    price: unsigned(price)?,
                })
            })
            .collect::<sqlx::Result<_>>()?,
        questions,
    })))
}

/// Gives each queued registration its user's weight, from how their registrations for other
/// events that have started ended.
async fn set_weights(
    conn: &mut PgConnection,
    id: &EventId,
    registrations: &mut [Registration],
    now: DateTime,
) -> sqlx::Result<()> {
    let queued: Vec<&str> = registrations
        .iter()
        .filter(|registration| registration.status == RegistrationStatus::Queued)
        .map(|registration| registration.user.0.as_str())
        .collect();
    if queued.is_empty() {
        return Ok(());
    }
    let mut history = past_outcomes(conn, id, &queued).await?;
    for registration in registrations
        .iter_mut()
        .filter(|registration| registration.status == RegistrationStatus::Queued)
    {
        let outcomes = history.remove(&registration.user.0).unwrap_or_default();
        registration.weight = domain::weight(outcomes, now);
    }
    Ok(())
}

/// The weight of a user who is about to sign up for the event, see [`domain::weight`].
pub async fn weight_of(
    conn: &mut PgConnection,
    id: &EventId,
    user: &UserId,
    now: DateTime,
) -> sqlx::Result<u32> {
    let mut history = past_outcomes(conn, id, &[user.0.as_str()]).await?;
    Ok(domain::weight(
        history.remove(&user.0).unwrap_or_default(),
        now,
    ))
}

/// How the users' registrations for other events ended, by user, in one query. Events that have
/// not started are left to [`domain::weight`], which ignores them.
async fn past_outcomes(
    conn: &mut PgConnection,
    id: &EventId,
    users: &[&str],
) -> sqlx::Result<HashMap<String, Vec<PastOutcome>>> {
    let rows: Vec<(String, String, DateTime)> = sqlx::query_as(
        "select r.user_id, r.status, e.start_date from registrations r \
         join events e on e.id = r.event_id \
         where r.user_id = any($1) and r.event_id <> $2",
    )
    .bind(users)
    .bind(&id.0)
    .fetch_all(&mut *conn)
    .await?;
    let mut history: HashMap<String, Vec<PastOutcome>> = HashMap::new();
    for (user, status, event_start) in rows {
        history.entry(user).or_default().push(PastOutcome {
            status: registration_status(&status)?,
            event_start,
        });
    }
    Ok(history)
}

/// Saves the event as the record holds it, adding it if it is new. Ticket options, questions and
/// registrations without an ID are added, and stored ones the record no longer has are removed.
pub async fn save(conn: &mut PgConnection, record: &EventRecord) -> sqlx::Result<()> {
    let id = &record.id.0;
    let info = &record.info;
    sqlx::query(
        "insert into events (id, poster_id, name, description, summary, category, location, \
         organizer, price, dress_code, includes_food, payment_instructions, swish_number, \
         start_date, end_date, signup_opens, signup_deadline, capacity, status, \
         allocation_strategy, new_tickets_announced, banner_id) \
         values ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17, $18, \
         $19, $20, $21, $22) \
         on conflict (id) do update set poster_id = $2, name = $3, description = $4, \
         summary = $5, category = $6, location = $7, organizer = $8, price = $9, \
         dress_code = $10, includes_food = $11, payment_instructions = $12, swish_number = $13, \
         start_date = $14, end_date = $15, signup_opens = $16, signup_deadline = $17, \
         capacity = $18, status = $19, allocation_strategy = $20, new_tickets_announced = $21, \
         banner_id = $22",
    )
    .bind(id)
    .bind(record.poster.as_ref().map(|poster| &poster.0))
    .bind(&record.name)
    .bind(&record.description)
    .bind(&info.summary)
    .bind(category_name(info.category))
    .bind(&info.location)
    .bind(&info.organizer)
    .bind(info.price.map(signed).transpose()?)
    .bind(&info.dress_code)
    .bind(info.includes_food)
    .bind(&info.payment_instructions)
    .bind(&info.swish_number)
    .bind(record.start)
    .bind(record.end)
    .bind(record.signup_opens)
    .bind(record.signup_deadline)
    .bind(record.capacity.map(signed).transpose()?)
    .bind(stored_status_name(record.status))
    .bind(allocation_name(record.allocation))
    .bind(record.new_tickets_announced)
    .bind(&record.banner_id)
    .execute(&mut *conn)
    .await?;

    save_organizers(conn, record).await?;
    let ticket_options = save_ticket_options(conn, record).await?;
    let questions = save_questions(conn, record).await?;
    save_registrations(conn, record).await?;
    remove_unused(conn, record, &ticket_options, &questions).await
}

async fn save_organizers(conn: &mut PgConnection, record: &EventRecord) -> sqlx::Result<()> {
    let organizers: Vec<&str> = record
        .organizers
        .iter()
        .map(|organizer| organizer.0.as_str())
        .collect();
    sqlx::query("delete from event_organizers where event_id = $1 and user_id <> all($2)")
        .bind(&record.id.0)
        .bind(&organizers)
        .execute(&mut *conn)
        .await?;
    sqlx::query(
        "insert into event_organizers (event_id, user_id) select $1, unnest($2::text[]) \
         on conflict do nothing",
    )
    .bind(&record.id.0)
    .bind(&organizers)
    .execute(&mut *conn)
    .await?;
    Ok(())
}

/// Updates and adds the ticket options, and returns the IDs of all of them. Removed ones go in
/// [`remove_unused`], once no registration refers to them.
async fn save_ticket_options(
    conn: &mut PgConnection,
    record: &EventRecord,
) -> sqlx::Result<Vec<i64>> {
    let mut ids = Vec::new();
    for option in &record.ticket_options {
        let price = signed(option.price)?;
        if let Some(TicketOptionId(option_id)) = option.id {
            sqlx::query(
                "update ticket_options set name = $3, price = $4 where id = $1 and event_id = $2",
            )
            .bind(option_id)
            .bind(&record.id.0)
            .bind(&option.name)
            .bind(price)
            .execute(&mut *conn)
            .await?;
            ids.push(option_id);
        } else {
            let option_id = sqlx::query_scalar(
                "insert into ticket_options (event_id, name, price) values ($1, $2, $3) \
                 returning id",
            )
            .bind(&record.id.0)
            .bind(&option.name)
            .bind(price)
            .fetch_one(&mut *conn)
            .await?;
            ids.push(option_id);
        }
    }
    Ok(ids)
}

/// Updates and adds the questions, at their place in the record, and returns the IDs of all of
/// them. Removed ones go in [`remove_unused`].
async fn save_questions(conn: &mut PgConnection, record: &EventRecord) -> sqlx::Result<Vec<i64>> {
    let mut ids = Vec::new();
    for (position, question) in record.questions.iter().enumerate() {
        let position =
            i32::try_from(position).map_err(|error| sqlx::Error::Encode(error.into()))?;
        let question_id = if let Some(QuestionId(question_id)) = question.id {
            sqlx::query(
                "update signup_questions set position = $3, prompt = $4, type = $5, \
                 required = $6 where id = $1 and event_id = $2",
            )
            .bind(question_id)
            .bind(&record.id.0)
            .bind(position)
            .bind(&question.prompt)
            .bind(question_kind_name(&question.kind))
            .bind(question.required)
            .execute(&mut *conn)
            .await?;
            sqlx::query("delete from signup_question_options where question_id = $1")
                .bind(question_id)
                .execute(&mut *conn)
                .await?;
            question_id
        } else {
            sqlx::query_scalar(
                "insert into signup_questions (event_id, position, prompt, type, required) \
                 values ($1, $2, $3, $4, $5) returning id",
            )
            .bind(&record.id.0)
            .bind(position)
            .bind(&question.prompt)
            .bind(question_kind_name(&question.kind))
            .bind(question.required)
            .fetch_one(&mut *conn)
            .await?
        };
        sqlx::query(
            "insert into signup_question_options (question_id, position, label) \
             select $1, position - 1, label from unnest($2::text[]) with ordinality \
             as options (label, position)",
        )
        .bind(question_id)
        .bind(question.kind.options())
        .execute(&mut *conn)
        .await?;
        ids.push(question_id);
    }
    Ok(ids)
}

/// Removes the stored registrations the record no longer has, updates and adds the rest, and
/// replaces their answers.
async fn save_registrations(conn: &mut PgConnection, record: &EventRecord) -> sqlx::Result<()> {
    let kept: Vec<i64> = record
        .registrations
        .iter()
        .filter_map(|registration| registration.id.map(|RegistrationId(id)| id))
        .collect();
    let removed: Vec<i64> =
        sqlx::query_scalar("select id from registrations where event_id = $1 and id <> all($2)")
            .bind(&record.id.0)
            .bind(&kept)
            .fetch_all(&mut *conn)
            .await?;
    sqlx::query("delete from signup_answers where registration_id = any($1)")
        .bind(&removed)
        .execute(&mut *conn)
        .await?;
    sqlx::query("delete from registrations where id = any($1)")
        .bind(&removed)
        .execute(&mut *conn)
        .await?;

    let mut answers: Vec<(i64, i64, &str)> = Vec::new();
    for registration in &record.registrations {
        let priority = registration.priority.map(signed).transpose()?;
        let status = registration_status_name(registration.status);
        let ticket_option = registration.ticket_option.map(|TicketOptionId(id)| id);
        let registration_id = if let Some(RegistrationId(registration_id)) = registration.id {
            sqlx::query(
                "update registrations set status = $2, cancelled_at = $3, priority = $4, \
                 ticket_option_id = $5, paid = $6, checked_in_at = $7 where id = $1",
            )
            .bind(registration_id)
            .bind(status)
            .bind(registration.cancelled_at)
            .bind(priority)
            .bind(ticket_option)
            .bind(registration.paid)
            .bind(registration.checked_in_at)
            .execute(&mut *conn)
            .await?;
            registration_id
        } else {
            sqlx::query_scalar(
                "insert into registrations (event_id, user_id, status, created_at, \
                 cancelled_at, priority, ticket_option_id, paid, checked_in_at) \
                 values ($1, $2, $3, $4, $5, $6, $7, $8, $9) returning id",
            )
            .bind(&record.id.0)
            .bind(&registration.user.0)
            .bind(status)
            .bind(registration.created_at)
            .bind(registration.cancelled_at)
            .bind(priority)
            .bind(ticket_option)
            .bind(registration.paid)
            .bind(registration.checked_in_at)
            .fetch_one(&mut *conn)
            .await?
        };
        for (QuestionId(question_id), values) in &registration.answers {
            for value in values {
                answers.push((registration_id, *question_id, value));
            }
        }
    }

    sqlx::query(
        "delete from signup_answers a using registrations r \
         where r.id = a.registration_id and r.event_id = $1",
    )
    .bind(&record.id.0)
    .execute(&mut *conn)
    .await?;
    let (registration_ids, rest): (Vec<i64>, Vec<(i64, &str)>) = answers
        .into_iter()
        .map(|(registration, question, value)| (registration, (question, value)))
        .unzip();
    let (question_ids, values): (Vec<i64>, Vec<&str>) = rest.into_iter().unzip();
    sqlx::query(
        "insert into signup_answers (registration_id, question_id, value) \
         select * from unnest($1::bigint[], $2::bigint[], $3::text[])",
    )
    .bind(&registration_ids)
    .bind(&question_ids)
    .bind(&values)
    .execute(&mut *conn)
    .await?;
    Ok(())
}

/// Removes the ticket options and questions the record no longer has, which is every stored one
/// not among the IDs just saved. Registrations that referred to them have been saved by now.
async fn remove_unused(
    conn: &mut PgConnection,
    record: &EventRecord,
    ticket_options: &[i64],
    questions: &[i64],
) -> sqlx::Result<()> {
    sqlx::query("delete from ticket_options where event_id = $1 and id <> all($2)")
        .bind(&record.id.0)
        .bind(ticket_options)
        .execute(&mut *conn)
        .await?;

    let removed: Vec<i64> =
        sqlx::query_scalar("select id from signup_questions where event_id = $1 and id <> all($2)")
            .bind(&record.id.0)
            .bind(questions)
            .fetch_all(&mut *conn)
            .await?;
    sqlx::query("delete from signup_question_options where question_id = any($1)")
        .bind(&removed)
        .execute(&mut *conn)
        .await?;
    sqlx::query("delete from signup_answers where question_id = any($1)")
        .bind(&removed)
        .execute(&mut *conn)
        .await?;
    sqlx::query("delete from signup_questions where id = any($1)")
        .bind(&removed)
        .execute(&mut *conn)
        .await?;
    Ok(())
}

fn question(row: QuestionRow) -> sqlx::Result<Question> {
    let kind = match row.kind.as_str() {
        "TEXT" => QuestionKind::Text,
        "SINGLE_CHOICE" => QuestionKind::SingleChoice(row.options),
        "MULTIPLE_CHOICE" => QuestionKind::MultipleChoice(row.options),
        "SCALE" => QuestionKind::Scale,
        "SCRAMBLED" => QuestionKind::Scrambled,
        other => return Err(unknown("question type", other)),
    };
    Ok(Question {
        id: Some(QuestionId(row.id)),
        prompt: row.prompt,
        kind,
        required: row.required,
    })
}

fn question_kind_name(kind: &QuestionKind) -> &'static str {
    match kind {
        QuestionKind::Text => "TEXT",
        QuestionKind::SingleChoice(_) => "SINGLE_CHOICE",
        QuestionKind::MultipleChoice(_) => "MULTIPLE_CHOICE",
        QuestionKind::Scale => "SCALE",
        QuestionKind::Scrambled => "SCRAMBLED",
    }
}

/// The answers by registration, with a choice question's values in the order of its options.
fn group_answers(
    answers: Vec<(i64, i64, String)>,
    questions: &[Question],
) -> HashMap<i64, Answers> {
    let mut grouped: HashMap<i64, Answers> = HashMap::new();
    for (registration, question, value) in answers {
        grouped
            .entry(registration)
            .or_default()
            .entry(QuestionId(question))
            .or_default()
            .push(value);
    }
    for answers in grouped.values_mut() {
        for (question_id, values) in answers.iter_mut() {
            let options = questions
                .iter()
                .find(|question| question.id == Some(*question_id))
                .map_or(&[][..], |question| question.kind.options());
            values.sort_by_key(|value| options.iter().position(|option| option == value));
        }
    }
    grouped
}

fn registration(row: RegistrationRow, answers: Answers) -> sqlx::Result<Registration> {
    Ok(Registration {
        id: Some(RegistrationId(row.id)),
        user: UserId(row.user_id),
        status: registration_status(&row.status)?,
        created_at: row.created_at,
        cancelled_at: row.cancelled_at,
        priority: row.priority.map(unsigned).transpose()?,
        ticket_option: row.ticket_option_id.map(TicketOptionId),
        paid: row.paid,
        checked_in_at: row.checked_in_at,
        answers,
        weight: 0,
    })
}

fn registration_status(name: &str) -> sqlx::Result<RegistrationStatus> {
    Ok(match name {
        "QUEUED" => RegistrationStatus::Queued,
        "ATTENDING" => RegistrationStatus::Attending,
        "CANCELLED" => RegistrationStatus::Cancelled,
        "NO_SHOW" => RegistrationStatus::NoShow,
        other => return Err(unknown("registration status", other)),
    })
}

fn registration_status_name(status: RegistrationStatus) -> &'static str {
    match status {
        RegistrationStatus::Queued => "QUEUED",
        RegistrationStatus::Attending => "ATTENDING",
        RegistrationStatus::Cancelled => "CANCELLED",
        RegistrationStatus::NoShow => "NO_SHOW",
    }
}

/// `FINISHED` was stored by an older version of the Java server. Finished follows from the clock,
/// so it is read as published.
fn stored_status(name: &str) -> sqlx::Result<StoredStatus> {
    Ok(match name {
        "DRAFT" => StoredStatus::Draft,
        "PUBLISHED" | "FINISHED" => StoredStatus::Published,
        "CANCELLED" => StoredStatus::Cancelled,
        other => return Err(unknown("event status", other)),
    })
}

fn stored_status_name(status: StoredStatus) -> &'static str {
    match status {
        StoredStatus::Draft => "DRAFT",
        StoredStatus::Published => "PUBLISHED",
        StoredStatus::Cancelled => "CANCELLED",
    }
}

fn category(name: &str) -> sqlx::Result<Category> {
    Ok(match name {
        "SITTNING" => Category::Sittning,
        "PUB" => Category::Pub,
        "STUDY_LIFE" => Category::StudyLife,
        other => return Err(unknown("category", other)),
    })
}

fn category_name(category: Category) -> &'static str {
    match category {
        Category::Sittning => "SITTNING",
        Category::Pub => "PUB",
        Category::StudyLife => "STUDY_LIFE",
    }
}

fn allocation(name: &str) -> sqlx::Result<Allocation> {
    Ok(match name {
        "FIRST_COME_FIRST_SERVED" => Allocation::FirstComeFirstServed,
        "WEIGHTED" => Allocation::Weighted,
        other => return Err(unknown("allocation strategy", other)),
    })
}

fn allocation_name(allocation: Allocation) -> &'static str {
    match allocation {
        Allocation::FirstComeFirstServed => "FIRST_COME_FIRST_SERVED",
        Allocation::Weighted => "WEIGHTED",
    }
}

fn unknown(what: &str, value: &str) -> sqlx::Error {
    sqlx::Error::Decode(format!("Unknown {what} {value:?}").into())
}

fn unsigned(value: i32) -> sqlx::Result<u32> {
    u32::try_from(value).map_err(|error| sqlx::Error::Decode(error.into()))
}

fn signed(value: u32) -> sqlx::Result<i32> {
    i32::try_from(value).map_err(|error| sqlx::Error::Encode(error.into()))
}

/// Which events a list holds and in what order, as the query parameters of `GET /api/events` and
/// `GET /api/me/events` give them.
#[derive(Debug, Default)]
pub struct Listing {
    /// Every word must appear in the name, description, summary, location or category label.
    pub words: Vec<String>,
    pub category: Option<Category>,
    /// Events that start on or after this day.
    pub from: Option<chrono::NaiveDate>,
    /// Events that start on or before this day.
    pub to: Option<chrono::NaiveDate>,
    pub sort: Sort,
    pub offset: i64,
    pub limit: Option<i64>,
    /// Leave out drafts, cancelled and finished events.
    pub listed_only: bool,
    /// Leave out finished events only.
    pub hide_finished: bool,
}

/// The orders a list can have. Events that are equal in one of them come soonest first.
#[derive(Debug, Default, Clone, Copy)]
pub enum Sort {
    #[default]
    StartAsc,
    StartDesc,
    NameAsc,
    NameDesc,
    PriceAsc,
    PriceDesc,
}

impl Sort {
    /// The `order by` columns. Names are compared in Swedish alphabetical order, ignoring case,
    /// and events without a price come last.
    fn order(self) -> &'static str {
        match self {
            Self::StartAsc => "e.start_date asc",
            Self::StartDesc => "e.start_date desc",
            Self::NameAsc => "lower(e.name) collate \"sv-SE-x-icu\" asc",
            Self::NameDesc => "lower(e.name) collate \"sv-SE-x-icu\" desc",
            Self::PriceAsc => "e.price asc nulls last",
            Self::PriceDesc => "e.price desc nulls last",
        }
    }
}

/// Whose drafts a list includes.
#[derive(Debug, Clone, Copy)]
pub enum Audience<'a> {
    /// The events the viewer may see: every one that has been published, and the drafts the
    /// viewer organizes. An admin sees every draft.
    Viewer(Option<&'a User>),
    /// Only the events the user organizes, drafts included.
    Organized(&'a User),
}

/// The IDs of the events in the list, in order.
pub async fn list(
    conn: &mut PgConnection,
    audience: Audience<'_>,
    listing: &Listing,
    now: DateTime,
) -> sqlx::Result<Vec<EventId>> {
    let mut query = QueryBuilder::<Postgres>::new("select e.id from events e where ");
    match audience {
        Audience::Viewer(None) => {
            query.push("e.status <> 'DRAFT'");
        }
        Audience::Viewer(Some(user)) if user.is_admin() => {
            query.push("true");
        }
        Audience::Viewer(Some(user)) => {
            query.push("(e.status <> 'DRAFT' or ");
            push_organized_by(&mut query, user);
            query.push(")");
        }
        Audience::Organized(user) => push_organized_by(&mut query, user),
    }
    if let Some(category) = listing.category {
        query
            .push(" and e.category = ")
            .push_bind(category_name(category));
    }
    if let Some(from) = listing.from {
        query
            .push(" and e.start_date >= ")
            .push_bind(from.and_time(NaiveTime::MIN));
    }
    if let Some(to) = listing.to {
        let end = to.succ_opt().unwrap_or(to).and_time(NaiveTime::MIN);
        query.push(" and e.start_date < ").push_bind(end);
    }
    for word in &listing.words {
        query
            .push(
                " and strpos(lower(concat(e.name, ' ', e.description, ' ', e.summary, ' ', \
                 e.location, ' ', case e.category when 'SITTNING' then 'Sittning' \
                 when 'PUB' then 'Pub & häng' when 'STUDY_LIFE' then 'Studieliv' end)), lower(",
            )
            .push_bind(word.as_str())
            .push(")) > 0");
    }
    if listing.listed_only {
        query
            .push(" and e.status = 'PUBLISHED' and e.end_date > ")
            .push_bind(now);
    } else if listing.hide_finished {
        query
            .push(" and not (e.status = 'PUBLISHED' and e.end_date <= ")
            .push_bind(now)
            .push(")");
    }
    query
        .push(" order by ")
        .push(listing.sort.order())
        .push(", e.start_date, e.id offset ")
        .push_bind(listing.offset);
    if let Some(limit) = listing.limit {
        query.push(" limit ").push_bind(limit);
    }
    let ids: Vec<String> = query.build_query_scalar().fetch_all(conn).await?;
    Ok(ids.into_iter().map(EventId).collect())
}

/// Adds the condition that the user is one of the event's organizers, by name or through the
/// group named as its organizer.
fn push_organized_by(query: &mut QueryBuilder<Postgres>, user: &User) {
    query
        .push("(exists (select 1 from event_organizers o where o.event_id = e.id and o.user_id = ")
        .push_bind(user.id.0.clone())
        .push(") or e.organizer = any(")
        .push_bind(user.groups.iter().cloned().collect::<Vec<String>>())
        .push("))");
}

/// Deletes the event and everything that belongs to it, including its banner.
pub async fn delete(conn: &mut PgConnection, id: &EventId) -> sqlx::Result<()> {
    let banner: Option<String> = sqlx::query_scalar("select banner_id from events where id = $1")
        .bind(&id.0)
        .fetch_one(&mut *conn)
        .await?;
    for statement in [
        "delete from signup_answers where registration_id in \
         (select id from registrations where event_id = $1)",
        "delete from registrations where event_id = $1",
        "delete from signup_question_options where question_id in \
         (select id from signup_questions where event_id = $1)",
        "delete from signup_questions where event_id = $1",
        "delete from ticket_options where event_id = $1",
        "delete from event_organizers where event_id = $1",
        "delete from events where id = $1",
    ] {
        sqlx::query(statement)
            .bind(&id.0)
            .execute(&mut *conn)
            .await?;
    }
    if let Some(banner) = banner {
        banners::delete(conn, &banner).await?;
    }
    Ok(())
}

//! Loading and saving whole events: the event with its organizers, ticket options, questions and
//! registrations, which [`Event`] changes together.
//!
//! A change to an event is made in one transaction: [`lock`] it, change it through [`Event`]'s
//! methods, and [`save`] its record. The lock makes changes to one event wait for each other, so
//! the rules always see what the last change saved.

use std::collections::HashMap;

use domain::{
    Allocation, Answers, Category, DateTime, Event, EventId, EventInfo, EventRecord, PastOutcome,
    Question, QuestionId, QuestionKind, Registration, RegistrationId, RegistrationStatus,
    StoredStatus, TicketOption, TicketOptionId, UserId,
};
use sqlx::PgConnection;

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
    let Some(row): Option<EventRow> =
        sqlx::query_as("select * from events where id = $1 for update")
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
    let rows: Vec<(String, String, DateTime)> = sqlx::query_as(
        "select r.user_id, r.status, e.start_date from registrations r \
         join events e on e.id = r.event_id \
         where r.user_id = any($1) and r.event_id <> $2 and e.start_date <= $3",
    )
    .bind(&queued)
    .bind(&id.0)
    .bind(now)
    .fetch_all(&mut *conn)
    .await?;
    let mut history: HashMap<String, Vec<PastOutcome>> = HashMap::new();
    for (user, status, event_start) in rows {
        history.entry(user).or_default().push(PastOutcome {
            status: registration_status(&status)?,
            event_start,
        });
    }
    for registration in registrations
        .iter_mut()
        .filter(|registration| registration.status == RegistrationStatus::Queued)
    {
        let outcomes = history.remove(&registration.user.0).unwrap_or_default();
        registration.weight = domain::weight(outcomes, now);
    }
    Ok(())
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

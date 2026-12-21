//! Signing up for events, and the organizers' view of who has signed up: the queue, payment,
//! check-in and no-shows.
//!
//! The rules live in the `domain` crate, see [`domain::Event`]. Routes that change a sign-up use
//! [`change`], which loads the event with a lock, runs one of the event's methods as the current
//! user, and saves it. A rule that the change breaks answers as a problem, see
//! [`ApiError::Rules`].
//!
//! The user's name, nick and food preferences are not part of the rules. They are loaded with
//! [`registrants::find_many`] when a route shows people.

use std::collections::{BTreeMap, HashMap, HashSet};

use axum::body::Bytes;
use axum::extract::{Path, State};
use axum::http::StatusCode;
use axum::http::header::{CONTENT_DISPOSITION, CONTENT_TYPE};
use axum::response::{IntoResponse, Response};
use axum::routing::{delete, get, post, put};
use axum::{Json, Router};
use axum_extra::extract::WithRejection;
use domain::{
    CheckIn, DateTime, Event, EventId, KarappCode, Registration, RegistrationId,
    RegistrationStatus, SignUp, User, UserId,
};
use serde::{Deserialize, Serialize};
use sqlx::PgPool;

use super::events::{
    EventView, QuestionView, TicketOptionView, change, change_and_tell, lock_visible,
};
use super::session::CurrentUser;
use super::{ApiError, AppState, wall_time};
use crate::clock;
use crate::db::events;
use crate::db::registrants::{self, Registrant};
use crate::notify::{self, Notice};

pub fn routes() -> Router<AppState> {
    Router::new()
        .route("/api/events/{id}/signups", get(list).post(sign_up))
        .route("/api/events/{id}/signups.csv", get(csv))
        .route("/api/events/{id}/signups/me", delete(cancel))
        .route("/api/events/{id}/signups/{user_id}/paid", put(set_paid))
        .route(
            "/api/events/{id}/signups/{user_id}/no-show",
            post(mark_no_show).delete(undo_no_show),
        )
        .route(
            "/api/events/{id}/signups/{user_id}/check-in",
            put(set_checked_in),
        )
        .route("/api/events/{id}/no-shows", post(mark_remaining_no_shows))
        .route("/api/events/{id}/check-ins", post(scan))
        .route("/api/events/{id}/queue", put(reorder_queue))
        .route("/api/events/{id}/participants", get(participants))
        .route("/api/me/signups", get(own_signups))
}

/// One of the current user's registrations: a spot or a place in the queue. The queue position
/// starts at 1 and is only there while queued.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct MyRegistrationView {
    event: EventView,
    status: &'static str,
    #[serde(skip_serializing_if = "Option::is_none")]
    queue_position: Option<usize>,
    #[serde(skip_serializing_if = "Option::is_none")]
    ticket: Option<TicketOptionView>,
    paid: bool,
}

impl MyRegistrationView {
    /// The user's registration for the event, or `None` if they hold neither a spot nor a place
    /// in the queue.
    fn of(event: &Event, user: &UserId, now: DateTime) -> Option<Self> {
        let registration = event.active_registration(user)?;
        let queued = registration.status == RegistrationStatus::Queued;
        Some(Self {
            event: EventView::of(event, now),
            status: if queued { "QUEUED" } else { "ATTENDING" },
            queue_position: queued.then(|| {
                event
                    .queue()
                    .position(|queued| queued.user == *user)
                    .map_or(0, |index| index + 1)
            }),
            ticket: ticket_of(event, registration),
            paid: registration.paid,
        })
    }
}

fn ticket_of(event: &Event, registration: &Registration) -> Option<TicketOptionView> {
    let id = registration.ticket_option?;
    event
        .ticket_options()
        .find(|option| option.id == Some(id))
        .map(TicketOptionView::of)
}

/// One answer in the body of `POST /api/events/{id}/signups`.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct AnswerBody {
    question_id: i64,
    values: Vec<String>,
}

/// The body of `POST /api/events/{id}/signups`. It can be left out altogether for no answers, and
/// the ticket option is only given for an event that has ticket options.
#[derive(Deserialize, Default)]
#[serde(rename_all = "camelCase")]
struct SignUpBody {
    #[serde(default)]
    answers: Vec<AnswerBody>,
    ticket_option_id: Option<i64>,
}

/// Signs the current user up. A spot is given if there is one, and a place in the queue
/// otherwise, which the answer says.
///
/// For a weighted event the guest's weight is worked out first, from how their registrations for
/// other events ended, and the rules put them in the queue accordingly.
async fn sign_up(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    body: Bytes,
) -> Result<(StatusCode, Json<MyRegistrationView>), ApiError> {
    let body: SignUpBody = if body.is_empty() {
        SignUpBody::default()
    } else {
        serde_json::from_slice(&body).map_err(|error| ApiError::BadRequest(error.to_string()))?
    };
    let mut answers = HashMap::new();
    for answer in body.answers {
        if answers
            .insert(domain::QuestionId(answer.question_id), answer.values)
            .is_some()
        {
            return Err(ApiError::BadRequest(
                "A question can only be answered once".into(),
            ));
        }
    }

    let now = clock::now();
    let user = &account.user;
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, user, now).await?;
    let weight = if event.record().allocation == domain::Allocation::Weighted {
        events::weight_of(&mut tx, &event.record().id, &user.id, now).await?
    } else {
        0
    };
    let status = event.sign_up(
        SignUp {
            guest: user.id.clone(),
            ticket_option: body.ticket_option_id.map(domain::TicketOptionId),
            answers,
            weight,
        },
        now,
    )?;
    events::save(&mut tx, event.record()).await?;
    if status == RegistrationStatus::Attending {
        let notice = Notice::admitted(&event.record().name, std::slice::from_ref(&user.id));
        notify::enqueue(&mut tx, &[notice]).await?;
    }
    tx.commit().await?;

    let view = MyRegistrationView::of(&event, &user.id, now).ok_or(ApiError::NotFound)?;
    Ok((StatusCode::CREATED, Json(view)))
}

/// Cancels the current user's sign-up. A freed spot goes to the next in the queue, who is told,
/// see [`Notice::admitted`]. The user is told too, see [`Notice::signup_cancelled`].
async fn cancel(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<EventView>, ApiError> {
    let user = &account.user;
    let (event, _) = change_and_tell(
        &pool,
        id,
        user,
        |event, now| event.cancel_signup(&user.id, now),
        |event, admitted| {
            let name = &event.record().name;
            vec![
                Notice::signup_cancelled(name, &user.id),
                Notice::admitted(name, admitted),
            ]
        },
    )
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

/// Every event where the current user holds a spot or a place in the queue, soonest first.
async fn own_signups(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
) -> Result<Json<Vec<MyRegistrationView>>, ApiError> {
    let now = clock::now();
    let mut conn = pool.acquire().await?;
    let mut views = Vec::new();
    for id in registrants::events_of(&mut *conn, &account.user.id).await? {
        if let Some(event) = events::find(&mut conn, &id, now).await? {
            views.extend(MyRegistrationView::of(&event, &account.user.id, now));
        }
    }
    Ok(Json(views))
}

/// One attendee as other users see them: the nick, which is left out if they have chosen not to
/// be shown.
#[derive(Serialize)]
struct ParticipantView {
    #[serde(skip_serializing_if = "Option::is_none")]
    nick: Option<String>,
}

/// Who is going, for any logged-in user who may see the event. The nicks are sorted without regard
/// to case, with the hidden ones last. The order says nothing about when anyone signed up, which
/// could otherwise give away who a hidden one is.
async fn participants(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<Vec<ParticipantView>>, ApiError> {
    let event = visible_event(&pool, id, &account.user).await?;
    let ids: Vec<&str> = event
        .attendees()
        .map(|registration| registration.user.0.as_str())
        .collect();
    let people = registrants::find_many(&pool, &ids).await?;
    let mut nicks: Vec<Option<String>> = people
        .into_values()
        .map(|person| person.shown_in_participant_lists.then_some(person.nick))
        .collect();
    nicks.sort_by_cached_key(|nick| {
        (
            nick.is_none(),
            nick.as_ref().map(|nick| nick.to_lowercase()),
        )
    });
    Ok(Json(
        nicks
            .into_iter()
            .map(|nick| ParticipantView { nick })
            .collect(),
    ))
}

/// One person's registration as an organizer sees it. `answers` holds the values they gave by
/// question ID, with the questions they did not answer left out.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct RegistrationView {
    registration_id: String,
    user_id: String,
    user_name: String,
    user_nick: String,
    food_preferences: Vec<String>,
    answers: BTreeMap<i64, Vec<String>>,
    #[serde(skip_serializing_if = "Option::is_none")]
    ticket: Option<TicketOptionView>,
    paid: bool,
    checked_in: bool,
}

impl RegistrationView {
    fn of(
        event: &Event,
        registration: &Registration,
        people: &HashMap<String, Registrant>,
    ) -> Self {
        let person = people.get(&registration.user.0);
        Self {
            registration_id: registration
                .id
                .map_or_else(String::new, |id| id.0.to_string()),
            user_id: registration.user.0.clone(),
            user_name: person.map(|person| person.name.clone()).unwrap_or_default(),
            user_nick: person.map(|person| person.nick.clone()).unwrap_or_default(),
            food_preferences: person
                .map(|person| person.food_preferences.clone())
                .unwrap_or_default(),
            answers: registration
                .answers
                .iter()
                .map(|(question, values)| (question.0, values.clone()))
                .collect(),
            ticket: ticket_of(event, registration),
            paid: registration.paid,
            checked_in: registration.checked_in_at.is_some(),
        }
    }
}

/// Everyone registered for an event: the attendees and the queue in the order of admission, the
/// attendees who were marked as no-shows, and the questions that the answers belong to.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct RegistrationsView {
    attendees: Vec<RegistrationView>,
    no_shows: Vec<RegistrationView>,
    queue: Vec<RegistrationView>,
    questions: Vec<QuestionView>,
}

impl RegistrationsView {
    /// Looks up the people in one query.
    async fn load(pool: &PgPool, event: &Event) -> Result<Self, ApiError> {
        let ids: Vec<&str> = event
            .attendees()
            .chain(event.no_shows())
            .chain(event.queue())
            .map(|registration| registration.user.0.as_str())
            .collect();
        let people = registrants::find_many(pool, &ids).await?;
        let views = |registrations: Vec<&Registration>| {
            registrations
                .into_iter()
                .map(|registration| RegistrationView::of(event, registration, &people))
                .collect()
        };
        Ok(Self {
            attendees: views(event.attendees().collect()),
            no_shows: views(event.no_shows().collect()),
            queue: views(event.queue().collect()),
            questions: event
                .record()
                .questions
                .iter()
                .map(QuestionView::of)
                .collect(),
        })
    }
}

/// Loads the event in the path without locking it, if the user may see it.
async fn visible_event(pool: &PgPool, id: String, user: &User) -> Result<Event, ApiError> {
    let mut conn = pool.acquire().await?;
    events::find(&mut conn, &EventId(id), clock::now())
        .await?
        .filter(|event| event.is_visible_to(Some(user)))
        .ok_or(ApiError::NotFound)
}

/// Loads the event for an organizer's view of the sign-ups.
async fn managed_event(pool: &PgPool, id: String, user: &User) -> Result<Event, ApiError> {
    let event = visible_event(pool, id, user).await?;
    if event.is_managed_by(user) {
        Ok(event)
    } else {
        Err(domain::Error::ManagersOnly.into())
    }
}

/// Everyone who has signed up, for the event's organizers and the admins.
async fn list(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let event = managed_event(&pool, id, &account.user).await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

/// The same list as a file for a spreadsheet, see [`csv_of`].
async fn csv(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Response, ApiError> {
    let event = managed_event(&pool, id, &account.user).await?;
    let view = RegistrationsView::load(&pool, &event).await?;
    Ok((
        [
            (CONTENT_TYPE, "text/csv; charset=utf-8"),
            (CONTENT_DISPOSITION, "attachment; filename=\"anmalda.csv\""),
        ],
        csv_of(&view),
    )
        .into_response())
}

/// The sign-up list as a CSV file for a spreadsheet: one row per registration, attendees first and
/// then the queue, with a column for each question.
///
/// Swedish Excel expects a semicolon between the columns, since it uses the comma as the decimal
/// mark, and only reads the file as UTF-8 if it starts with a byte order mark. Both are done here.
/// The headers and statuses are Swedish, since the file is for the organizers to read.
fn csv_of(view: &RegistrationsView) -> String {
    let mut csv = String::from('\u{feff}');
    let mut header = vec![
        "Status".to_owned(),
        "Närvaro".to_owned(),
        "Namn".to_owned(),
        "Nick".to_owned(),
        "Matpreferenser".to_owned(),
    ];
    header.extend(
        view.questions
            .iter()
            .map(|question| question.prompt.clone()),
    );
    push_row(&mut csv, &header);
    let rows = view
        .attendees
        .iter()
        .map(|person| ("Deltar", if person.checked_in { "Här" } else { "" }, person))
        .chain(
            view.no_shows
                .iter()
                .map(|person| ("Deltar", "Uteblev", person)),
        )
        .chain(view.queue.iter().map(|person| ("Kö", "", person)));
    for (status, attendance, person) in rows {
        let mut cells = vec![
            status.to_owned(),
            attendance.to_owned(),
            person.user_name.clone(),
            person.user_nick.clone(),
            person.food_preferences.join(", "),
        ];
        cells.extend(view.questions.iter().map(|question| {
            person
                .answers
                .get(&question.id)
                .map(|values| values.join(", "))
                .unwrap_or_default()
        }));
        push_row(&mut csv, &cells);
    }
    csv
}

fn push_row(csv: &mut String, cells: &[String]) {
    let cells: Vec<String> = cells.iter().map(|cell| escaped(cell)).collect();
    csv.push_str(&cells.join(";"));
    csv.push_str("\r\n");
}

/// A cell that starts with one of `=+-@` or a tab or carriage return is run as a formula by a
/// spreadsheet, so an answer like `=HYPERLINK(...)` could do something when the organizer opens
/// the file. A leading apostrophe makes it plain text. A cell with a delimiter, quote or line
/// break is quoted.
fn escaped(value: &str) -> String {
    let text = if value.starts_with(['=', '+', '-', '@', '\t', '\r']) {
        format!("'{value}")
    } else {
        value.to_owned()
    };
    if text.contains([';', ',', '"', '\n', '\r']) {
        format!("\"{}\"", text.replace('"', "\"\""))
    } else {
        text
    }
}

/// The body of `PUT /api/events/{id}/signups/{userId}/paid`.
#[derive(Deserialize)]
struct PaidBody {
    paid: bool,
}

/// Marks whether a guest with a spot has paid.
async fn set_paid(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
    WithRejection(Json(body), _): WithRejection<Json<PaidBody>, ApiError>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, _| {
        event.mark_paid(&account.user, &UserId(user_id), body.paid)
    })
    .await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

/// Marks an attendee as a no-show, which weighs on their place in later queues of weighted
/// events. Only after the event has finished.
async fn mark_no_show(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
) -> Result<Json<EventView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.mark_no_show(&account.user, &UserId(user_id), now)
    })
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

async fn undo_no_show(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.undo_no_show(&account.user, &UserId(user_id), now)
    })
    .await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

/// Marks everyone with a spot who has not been checked in as a no-show. Refused if nobody has
/// been checked in.
async fn mark_remaining_no_shows(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.mark_remaining_no_shows(&account.user, now)
    })
    .await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

/// The body of `PUT /api/events/{id}/signups/{userId}/check-in`.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct CheckInBody {
    checked_in: bool,
}

/// Checks a guest in from the participant list, or takes the check-in back. Only someone with a
/// spot, or marked as a no-show, can be checked in: a guest in the queue or without a sign-up
/// answers like a user who is not an attendee.
async fn set_checked_in(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path((id, user_id)): Path<(String, String)>,
    WithRejection(Json(body), _): WithRejection<Json<CheckInBody>, ApiError>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let guest = UserId(user_id);
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        if body.checked_in {
            match event.check_in(&account.user, &guest, now)? {
                CheckIn::CheckedIn | CheckIn::AlreadyCheckedIn => Ok(()),
                CheckIn::Queued | CheckIn::NotSignedUp => Err(domain::Error::NotAnAttendee),
            }
        } else {
            event.undo_check_in(&account.user, &guest, now)
        }
    })
    .await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

/// The body of `POST /api/events/{id}/check-ins`: the text of the scanned QR code.
#[derive(Deserialize)]
struct ScanBody {
    code: String,
}

/// What a scanned code led to. `guest` is left out when it led to no sign-up, and `checkedInAt`
/// when the guest is not checked in.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct CheckInView {
    outcome: &'static str,
    #[serde(skip_serializing_if = "Option::is_none")]
    guest: Option<RegistrationView>,
    #[serde(with = "wall_time::optional", skip_serializing_if = "Option::is_none")]
    checked_in_at: Option<DateTime>,
}

/// Checks in the guest whose kårapp code was scanned.
///
/// The code only says who someone claims to be, see [`KarappCode`]: the user with that Chalmers ID
/// who has signed up is checked in, and the person at the door compares the name in the answer.
/// A code that is not from the kårapp or has expired answers with its outcome, like one that leads
/// to nobody, and checks in no one.
async fn scan(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    WithRejection(Json(body), _): WithRejection<Json<ScanBody>, ApiError>,
) -> Result<Json<CheckInView>, ApiError> {
    let now = clock::now();
    let by = &account.user;
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, by, now).await?;
    if !event.is_managed_by(by) {
        return Err(domain::Error::ManagersOnly.into());
    }
    let outcome_only = |outcome| {
        Json(CheckInView {
            outcome,
            guest: None,
            checked_in_at: None,
        })
    };
    let Some(code) = KarappCode::parse(&body.code) else {
        return Ok(outcome_only("INVALID"));
    };
    if code.is_expired_at(chrono::Utc::now()) {
        return Ok(outcome_only("EXPIRED"));
    }

    let owners: HashSet<UserId> = registrants::with_cid(&mut *tx, &code.cid)
        .await?
        .into_iter()
        .collect();
    let guest = event
        .record()
        .registrations
        .iter()
        .find(|registration| {
            registration.status != RegistrationStatus::Cancelled
                && owners.contains(&registration.user)
        })
        .map(|registration| registration.user.clone());
    let Some(guest) = guest else {
        event.require_check_in_open(now)?;
        return Ok(outcome_only("NOT_SIGNED_UP"));
    };
    let result = event.check_in(by, &guest, now)?;
    if result == CheckIn::CheckedIn {
        events::save(&mut tx, event.record()).await?;
    }
    tx.commit().await?;

    let registration = event
        .record()
        .registrations
        .iter()
        .find(|registration| {
            registration.user == guest && registration.status != RegistrationStatus::Cancelled
        })
        .ok_or(ApiError::NotFound)?;
    let people = registrants::find_many(&pool, &[guest.0.as_str()]).await?;
    Ok(Json(CheckInView {
        outcome: match result {
            CheckIn::CheckedIn => "CHECKED_IN",
            CheckIn::AlreadyCheckedIn => "ALREADY_CHECKED_IN",
            CheckIn::Queued => "QUEUED",
            CheckIn::NotSignedUp => "NOT_SIGNED_UP",
        },
        guest: Some(RegistrationView::of(&event, registration, &people)),
        checked_in_at: registration.checked_in_at,
    }))
}

/// The body of `PUT /api/events/{id}/queue`: the queue as the organizer saw it, and the order
/// they want, both as registration IDs.
#[derive(Deserialize)]
struct ReorderBody {
    expected: Vec<String>,
    order: Vec<String>,
}

/// Saves a new order for the queue, which the guests are admitted in from then on. `expected` is
/// the queue the organizer started from, so a queue that has changed since is refused, see
/// [`domain::Error::QueueChanged`].
async fn reorder_queue(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    WithRejection(Json(body), _): WithRejection<Json<ReorderBody>, ApiError>,
) -> Result<Json<RegistrationsView>, ApiError> {
    let ids = |texts: Vec<String>| -> Result<Vec<RegistrationId>, ApiError> {
        texts
            .iter()
            .map(|text| {
                text.parse()
                    .map(RegistrationId)
                    .map_err(|_| ApiError::BadRequest(format!("{text:?} is not a registration ID")))
            })
            .collect()
    };
    let expected = ids(body.expected)?;
    let order = ids(body.order)?;
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.reorder_queue(&account.user, &expected, &order, now)
    })
    .await?;
    Ok(Json(RegistrationsView::load(&pool, &event).await?))
}

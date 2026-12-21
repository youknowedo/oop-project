//! The events themselves: listing, viewing, creating, editing, publishing, cancelling, banners
//! and sign-up questions. Who organizes an event is in [`super::organizers`], and signing up is
//! in the sign-ups routes.
//!
//! The rules live in the `domain` crate. A route here loads the event, asks `domain` to change
//! it as the current user, and saves it, all in one database transaction. Loading with
//! [`events::lock`] makes changes to one event wait for each other, so the rules always see what
//! the last change saved.

use axum::body::Bytes;
use axum::extract::{DefaultBodyLimit, Path, Query, State};
use axum::http::StatusCode;
use axum::http::header::{CACHE_CONTROL, CONTENT_TYPE, HeaderName};
use axum::response::{IntoResponse, Response};
use axum::routing::{get, post, put};
use axum::{Json, Router};
use axum_extra::extract::WithRejection;
use chrono::NaiveDate;
use domain::{
    Allocation, Category, DateTime, Event, EventDetails, EventId, EventInfo, Question,
    QuestionDraft, QuestionKind, Status, TicketOption, TicketOptionChange, TicketOptionId, User,
};
use serde::{Deserialize, Serialize};
use sqlx::{PgConnection, PgPool};

use super::session::{CurrentUser, MaybeUser};
use super::{ApiError, AppState, wall_time};
use crate::clock;
use crate::db::banners::{self, Banner};
use crate::db::events::{self, Audience, Listing, Sort};
use crate::notify::{self, Notice};

pub fn routes() -> Router<AppState> {
    Router::new()
        .route("/api/events", get(list).post(create))
        .route(
            "/api/events/{id}",
            get(view).put(update).delete(cancel_or_delete),
        )
        .route("/api/events/{id}/publish", post(publish))
        .route("/api/events/{id}/close-signup", post(close_signup))
        .route(
            "/api/events/{id}/banner",
            get(banner).put(replace_banner).delete(remove_banner),
        )
        .route("/api/events/{id}/questions", put(replace_questions))
        .route("/api/me/events", get(own_events))
        .layer(DefaultBodyLimit::max(banners::MAX_BYTES * 2))
}

/// The JSON shape of an event, which every route that answers with one shares.
///
/// A value that is not set is left out of the JSON, as the Java server did, so the web app
/// reads it as `undefined`.
#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct EventView {
    id: String,
    name: String,
    description: String,
    summary: String,
    category: CategoryName,
    location: String,
    organizer: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    price: Option<u32>,
    dress_code: String,
    includes_food: bool,
    #[serde(skip_serializing_if = "Option::is_none")]
    payment_instructions: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    swish_number: Option<String>,
    ticket_options: Vec<TicketOptionView>,
    #[serde(with = "wall_time")]
    date: DateTime,
    #[serde(with = "wall_time")]
    end_date: DateTime,
    #[serde(with = "wall_time::optional", skip_serializing_if = "Option::is_none")]
    signup_opens: Option<DateTime>,
    #[serde(with = "wall_time")]
    signup_deadline: DateTime,
    #[serde(skip_serializing_if = "Option::is_none")]
    capacity: Option<u32>,
    allocation_strategy: AllocationName,
    #[serde(skip_serializing_if = "Option::is_none")]
    available_spots: Option<u32>,
    attendee_count: usize,
    signup_open: bool,
    signup_upcoming: bool,
    status: &'static str,
    organizer_ids: Vec<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    banner_id: Option<String>,
    questions: Vec<QuestionView>,
}

#[derive(Serialize)]
pub struct TicketOptionView {
    id: i64,
    name: String,
    price: u32,
}

impl TicketOptionView {
    pub fn of(option: &TicketOption) -> Self {
        Self {
            id: option.id.map_or(0, |id| id.0),
            name: option.name.clone(),
            price: option.price,
        }
    }
}

/// A question people answer when they sign up, as the web app reads it. Only the choice types
/// have options.
#[derive(Serialize)]
pub struct QuestionView {
    pub(super) id: i64,
    pub(super) prompt: String,
    #[serde(rename = "type")]
    kind: QuestionType,
    required: bool,
    options: Vec<String>,
}

impl EventView {
    /// The event as seen at `now`, which decides its status and whether sign-up is open.
    pub fn of(event: &Event, now: DateTime) -> Self {
        let record = event.record();
        let info = &record.info;
        Self {
            id: record.id.0.clone(),
            name: record.name.clone(),
            description: record.description.clone(),
            summary: info.summary.clone(),
            category: info.category.into(),
            location: info.location.clone(),
            organizer: info.organizer.clone(),
            price: info.price,
            dress_code: info.dress_code.clone(),
            includes_food: info.includes_food,
            payment_instructions: info.payment_instructions.clone(),
            swish_number: info.swish_number.clone(),
            ticket_options: event.ticket_options().map(TicketOptionView::of).collect(),
            date: record.start,
            end_date: record.end,
            signup_opens: record.signup_opens,
            signup_deadline: record.signup_deadline,
            capacity: record.capacity,
            allocation_strategy: record.allocation.into(),
            available_spots: event.available_spots(),
            attendee_count: event.attendees().count(),
            signup_open: event.can_sign_up(now),
            signup_upcoming: event.is_signup_upcoming(now),
            status: match event.status_at(now) {
                Status::Draft => "DRAFT",
                Status::Published => "PUBLISHED",
                Status::Cancelled => "CANCELLED",
                Status::Finished => "FINISHED",
            },
            organizer_ids: record
                .organizers
                .iter()
                .map(|organizer| organizer.0.clone())
                .collect(),
            banner_id: record.banner_id.clone(),
            questions: record.questions.iter().map(QuestionView::of).collect(),
        }
    }
}

impl QuestionView {
    pub fn of(question: &Question) -> Self {
        Self {
            id: question.id.map_or(0, |id| id.0),
            prompt: question.prompt.clone(),
            kind: (&question.kind).into(),
            required: question.required,
            options: question.kind.options().to_vec(),
        }
    }
}

/// The names the JSON gives to an event's category.
#[derive(Serialize, Deserialize, Clone, Copy)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
enum CategoryName {
    Sittning,
    Pub,
    StudyLife,
}

impl From<Category> for CategoryName {
    fn from(category: Category) -> Self {
        match category {
            Category::Sittning => Self::Sittning,
            Category::Pub => Self::Pub,
            Category::StudyLife => Self::StudyLife,
        }
    }
}

impl From<CategoryName> for Category {
    fn from(name: CategoryName) -> Self {
        match name {
            CategoryName::Sittning => Self::Sittning,
            CategoryName::Pub => Self::Pub,
            CategoryName::StudyLife => Self::StudyLife,
        }
    }
}

/// The names the JSON gives to how spots are allocated.
#[derive(Serialize, Deserialize, Clone, Copy)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
enum AllocationName {
    FirstComeFirstServed,
    Weighted,
}

impl From<Allocation> for AllocationName {
    fn from(allocation: Allocation) -> Self {
        match allocation {
            Allocation::FirstComeFirstServed => Self::FirstComeFirstServed,
            Allocation::Weighted => Self::Weighted,
        }
    }
}

impl From<AllocationName> for Allocation {
    fn from(name: AllocationName) -> Self {
        match name {
            AllocationName::FirstComeFirstServed => Self::FirstComeFirstServed,
            AllocationName::Weighted => Self::Weighted,
        }
    }
}

/// The names the JSON gives to the kinds of questions.
#[derive(Serialize, Deserialize, Clone, Copy)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
enum QuestionType {
    Text,
    SingleChoice,
    MultipleChoice,
    Scale,
    Scrambled,
}

impl From<&QuestionKind> for QuestionType {
    fn from(kind: &QuestionKind) -> Self {
        match kind {
            QuestionKind::Text => Self::Text,
            QuestionKind::SingleChoice(_) => Self::SingleChoice,
            QuestionKind::MultipleChoice(_) => Self::MultipleChoice,
            QuestionKind::Scale => Self::Scale,
            QuestionKind::Scrambled => Self::Scrambled,
        }
    }
}

/// The query string of the lists of events. Every parameter is optional.
///
/// `listed` leaves out drafts, cancelled and finished events. `hideFinished` leaves out the
/// finished ones only, so an organizer still sees drafts and cancelled events.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ListQuery {
    q: Option<String>,
    category: Option<CategoryName>,
    from: Option<NaiveDate>,
    to: Option<NaiveDate>,
    sort: Option<SortName>,
    offset: Option<i64>,
    limit: Option<i64>,
    listed: Option<bool>,
    hide_finished: Option<bool>,
}

/// The orders a list can have, as the query string names them.
#[derive(Deserialize, Clone, Copy)]
#[serde(rename_all = "kebab-case")]
enum SortName {
    StartAsc,
    StartDesc,
    NameAsc,
    NameDesc,
    PriceAsc,
    PriceDesc,
}

/// The most events one page can hold.
const MAX_LIMIT: i64 = 100;

impl ListQuery {
    /// Checks the query. The text is split into words, and blank parameters count as missing.
    fn listing(self) -> Result<Listing, ApiError> {
        let offset = self.offset.unwrap_or(0);
        if offset < 0
            || self
                .limit
                .is_some_and(|limit| !(1..=MAX_LIMIT).contains(&limit))
        {
            return Err(ApiError::BadRequest("Invalid offset or limit".into()));
        }
        if self.from.zip(self.to).is_some_and(|(from, to)| from > to) {
            return Err(ApiError::BadRequest(
                "From date must be on or before to date".into(),
            ));
        }
        Ok(Listing {
            words: self
                .q
                .unwrap_or_default()
                .split_whitespace()
                .map(str::to_owned)
                .collect(),
            category: self.category.map(Category::from),
            from: self.from,
            to: self.to,
            sort: match self.sort {
                None | Some(SortName::StartAsc) => Sort::StartAsc,
                Some(SortName::StartDesc) => Sort::StartDesc,
                Some(SortName::NameAsc) => Sort::NameAsc,
                Some(SortName::NameDesc) => Sort::NameDesc,
                Some(SortName::PriceAsc) => Sort::PriceAsc,
                Some(SortName::PriceDesc) => Sort::PriceDesc,
            },
            offset,
            limit: self.limit,
            listed_only: self.listed.unwrap_or(false),
            hide_finished: self.hide_finished.unwrap_or(false),
        })
    }
}

/// The events in the list, loaded one by one in the order the query gave them.
async fn load_list(
    pool: &PgPool,
    audience: Audience<'_>,
    listing: &Listing,
) -> Result<Json<Vec<EventView>>, ApiError> {
    let now = clock::now();
    let mut conn = pool.acquire().await?;
    let mut views = Vec::new();
    for id in events::list(&mut conn, audience, listing, now).await? {
        if let Some(event) = events::find(&mut conn, &id, now).await? {
            views.push(EventView::of(&event, now));
        }
    }
    Ok(Json(views))
}

/// The events the viewer may see: every published one, and the drafts they organize. Works
/// without login.
async fn list(
    State(pool): State<PgPool>,
    MaybeUser(viewer): MaybeUser,
    WithRejection(Query(query), _): WithRejection<Query<ListQuery>, ApiError>,
) -> Result<Json<Vec<EventView>>, ApiError> {
    let user = viewer.as_ref().map(|account| &account.user);
    load_list(&pool, Audience::Viewer(user), &query.listing()?).await
}

/// The events the current organizer organizes, drafts included.
async fn own_events(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    WithRejection(Query(query), _): WithRejection<Query<ListQuery>, ApiError>,
) -> Result<Json<Vec<EventView>>, ApiError> {
    if !account.user.can_organize() {
        return Err(domain::Error::OrganizersOnly.into());
    }
    load_list(&pool, Audience::Organized(&account.user), &query.listing()?).await
}

/// One event. A draft nobody may see answers 404, like an ID that does not exist, so nobody can
/// tell that it is there.
async fn view(
    State(pool): State<PgPool>,
    MaybeUser(viewer): MaybeUser,
    Path(id): Path<String>,
) -> Result<Json<EventView>, ApiError> {
    let now = clock::now();
    let mut conn = pool.acquire().await?;
    let event = events::find(&mut conn, &EventId(id), now)
        .await?
        .filter(|event| event.is_visible_to(viewer.as_ref().map(|account| &account.user)))
        .ok_or(ApiError::NotFound)?;
    Ok(Json(EventView::of(&event, now)))
}

/// The body of `POST /api/events` and `PUT /api/events/{id}`. Times are Swedish wall-clock times.
///
/// A missing text is the same as a blank one, which the rules refuse. The fields the rules cannot
/// do without, such as the dates, are required, and a body without them answers 400.
#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct EventBody {
    #[serde(default)]
    name: String,
    description: String,
    #[serde(default)]
    summary: String,
    category: CategoryName,
    #[serde(default)]
    location: String,
    #[serde(default)]
    organizer: String,
    price: Option<u32>,
    dress_code: String,
    #[serde(default)]
    includes_food: bool,
    payment_instructions: Option<String>,
    swish_number: Option<String>,
    #[serde(default)]
    ticket_options: Vec<TicketOptionBody>,
    #[serde(with = "wall_time")]
    date: DateTime,
    #[serde(with = "wall_time")]
    end_date: DateTime,
    capacity: Option<u32>,
    #[serde(default, with = "wall_time::optional")]
    signup_opens: Option<DateTime>,
    #[serde(default, with = "wall_time::optional")]
    signup_deadline: Option<DateTime>,
    allocation_strategy: Option<AllocationName>,
}

/// A ticket option in an [`EventBody`]. The ID is only set for one the event already has.
#[derive(Deserialize)]
struct TicketOptionBody {
    id: Option<i64>,
    name: String,
    price: u32,
}

impl EventBody {
    /// What the organizer sets. A missing allocation keeps `current`, or the default for a new
    /// event.
    fn details(self, current: Option<Allocation>) -> EventDetails {
        EventDetails {
            name: self.name,
            description: self.description,
            info: EventInfo {
                summary: self.summary,
                category: self.category.into(),
                location: self.location,
                organizer: self.organizer,
                price: self.price,
                dress_code: self.dress_code,
                includes_food: self.includes_food,
                payment_instructions: self.payment_instructions,
                swish_number: self.swish_number,
            },
            ticket_options: self
                .ticket_options
                .into_iter()
                .map(|option| TicketOptionChange {
                    id: option.id.map(TicketOptionId),
                    name: option.name,
                    price: option.price,
                })
                .collect(),
            start: self.date,
            end: self.end_date,
            capacity: self.capacity,
            signup_opens: self.signup_opens,
            signup_deadline: self.signup_deadline,
            allocation: self
                .allocation_strategy
                .map(Allocation::from)
                .or(current)
                .unwrap_or_default(),
        }
    }
}

/// Creates an event as a private draft, with the current user as its first organizer. Publishing
/// is a separate step, [`publish`].
async fn create(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    WithRejection(Json(body), _): WithRejection<Json<EventBody>, ApiError>,
) -> Result<(StatusCode, Json<EventView>), ApiError> {
    let now = clock::now();
    let id = EventId(uuid::Uuid::new_v4().to_string());
    let event = Event::create(id, &account.user, body.details(None), now)?;
    let mut tx = pool.begin().await?;
    events::save(&mut tx, event.record()).await?;
    let saved = events::lock(&mut tx, &event.record().id, now)
        .await?
        .ok_or(ApiError::NotFound)?;
    tx.commit().await?;
    Ok((StatusCode::CREATED, Json(EventView::of(&saved, now))))
}

/// Loads the event in the path and locks it until the transaction ends. An event the user may
/// not see answers 404, just like one that does not exist.
pub(super) async fn lock_visible(
    conn: &mut PgConnection,
    id: String,
    user: &User,
    now: DateTime,
) -> Result<Event, ApiError> {
    events::lock(conn, &EventId(id), now)
        .await?
        .filter(|event| event.is_visible_to(Some(user)))
        .ok_or(ApiError::NotFound)
}

/// Changes the event in the path as the current user and answers with it.
///
/// The change gets the event and the time, and returns whatever the route needs afterwards, such
/// as who was admitted from the queue. Nothing is saved if it fails.
pub(super) async fn change<T>(
    pool: &PgPool,
    id: String,
    user: &User,
    change: impl FnOnce(&mut Event, DateTime) -> domain::Result<T>,
) -> Result<(Event, T), ApiError> {
    change_and_tell(pool, id, user, change, |_, _| Vec::new()).await
}

/// Like [`change`], and `tell` says from the changed event and what the change returned who is to
/// be notified. The notices are queued in the same transaction as the change, see [`notify`].
pub(super) async fn change_and_tell<T>(
    pool: &PgPool,
    id: String,
    user: &User,
    change: impl FnOnce(&mut Event, DateTime) -> domain::Result<T>,
    tell: impl FnOnce(&Event, &T) -> Vec<Notice>,
) -> Result<(Event, T), ApiError> {
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, user, now).await?;
    let result = change(&mut event, now)?;
    events::save(&mut tx, event.record()).await?;
    notify::enqueue(&mut tx, &tell(&event, &result)).await?;
    tx.commit().await?;
    Ok((event, result))
}

/// Edits the event. A raised capacity admits users from the queue, and they are told, see
/// [`Notice::admitted`].
async fn update(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    WithRejection(Json(body), _): WithRejection<Json<EventBody>, ApiError>,
) -> Result<Json<EventView>, ApiError> {
    let (event, _) = change_and_tell(
        &pool,
        id,
        &account.user,
        |event, now| {
            let details = body.details(Some(event.record().allocation));
            event.update(&account.user, details, now)
        },
        |event, admitted| vec![Notice::admitted(&event.record().name, admitted)],
    )
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

async fn publish(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<EventView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.publish(&account.user, now)
    })
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

/// Moves the sign-up deadline to now.
async fn close_signup(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<EventView>, ApiError> {
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.close_signup(&account.user, now)
    })
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

/// What `DELETE /api/events/{id}` did.
#[derive(Serialize)]
#[serde(untagged)]
enum Removed {
    /// A draft was deleted.
    Deleted { deleted: bool },
    /// A published event was cancelled, and is shown as it was left.
    Cancelled(Box<EventView>),
}

/// Deletes a draft, and cancels a published event that has not started, keeping its
/// registrations. The people who had a spot or a place in the queue are told, see
/// [`Notice::event_cancelled`].
async fn cancel_or_delete(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<Removed>, ApiError> {
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, &account.user, now).await?;
    if !event.is_managed_by(&account.user) {
        return Err(domain::Error::ManagersOnly.into());
    }
    if event.is_draft() {
        events::delete(&mut tx, &event.record().id).await?;
        tx.commit().await?;
        return Ok(Json(Removed::Deleted { deleted: true }));
    }
    let recipients: Vec<_> = if event.status_at(now) == Status::Published {
        event
            .attendees()
            .chain(event.queue())
            .map(|registration| registration.user.clone())
            .collect()
    } else {
        Vec::new()
    };
    event.cancel(&account.user, now)?;
    events::save(&mut tx, event.record()).await?;
    let notice = Notice::event_cancelled(&event.record().name, &recipients);
    notify::enqueue(&mut tx, &[notice]).await?;
    tx.commit().await?;
    Ok(Json(Removed::Cancelled(Box::new(EventView::of(
        &event,
        clock::now(),
    )))))
}

/// Replaces the banner with the image in the body, which can be a JPEG, PNG or WebP of at most
/// 2 MB. The old image is removed. The event's new `bannerId` is in the answer.
async fn replace_banner(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    body: Bytes,
) -> Result<Json<EventView>, ApiError> {
    let banner = Banner::new(body.to_vec())?;
    set_banner(&pool, id, &account.user, Some(&banner)).await
}

async fn remove_banner(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
) -> Result<Json<EventView>, ApiError> {
    set_banner(&pool, id, &account.user, None).await
}

/// Stores the new image before the event refers to it, and removes the previous one after.
async fn set_banner(
    pool: &PgPool,
    id: String,
    user: &User,
    banner: Option<&Banner>,
) -> Result<Json<EventView>, ApiError> {
    let now = clock::now();
    let mut tx = pool.begin().await?;
    let mut event = lock_visible(&mut tx, id, user, now).await?;
    let previous = event.record().banner_id.clone();
    let new_id = match banner {
        Some(banner) => Some(banners::insert(&mut tx, banner).await?),
        None => None,
    };
    event.change_banner(user, new_id, now)?;
    events::save(&mut tx, event.record()).await?;
    if let Some(previous) = previous {
        banners::delete(&mut tx, &previous).await?;
    }
    tx.commit().await?;
    Ok(Json(EventView::of(&event, now)))
}

/// The banner image. It is cached privately, because a draft's banner is only for its
/// organizers. The web app adds the banner's ID to the URL, so a new banner is not hidden by an
/// old one in the cache.
async fn banner(
    State(pool): State<PgPool>,
    MaybeUser(viewer): MaybeUser,
    Path(id): Path<String>,
) -> Result<Response, ApiError> {
    let now = clock::now();
    let mut conn = pool.acquire().await?;
    let event = events::find(&mut conn, &EventId(id), now)
        .await?
        .filter(|event| event.is_visible_to(viewer.as_ref().map(|account| &account.user)))
        .ok_or(ApiError::NotFound)?;
    let (content_type, data) = match &event.record().banner_id {
        Some(banner_id) => banners::find(&mut conn, banner_id).await?,
        None => None,
    }
    .ok_or(ApiError::NotFound)?;
    Ok((
        [
            (CONTENT_TYPE, content_type),
            (CACHE_CONTROL, "private, max-age=86400".to_owned()),
            (
                HeaderName::from_static("x-content-type-options"),
                "nosniff".to_owned(),
            ),
        ],
        data,
    )
        .into_response())
}

/// The body of `PUT /api/events/{id}/questions`: all the questions, in the order they are shown.
#[derive(Deserialize)]
struct QuestionsBody {
    questions: Vec<QuestionBody>,
}

#[derive(Deserialize)]
struct QuestionBody {
    #[serde(default)]
    prompt: String,
    #[serde(rename = "type")]
    kind: QuestionType,
    #[serde(default)]
    required: bool,
    #[serde(default)]
    options: Vec<String>,
}

impl From<QuestionBody> for QuestionDraft {
    fn from(body: QuestionBody) -> Self {
        let kind = match body.kind {
            QuestionType::Text => QuestionKind::Text,
            QuestionType::SingleChoice => QuestionKind::SingleChoice(body.options),
            QuestionType::MultipleChoice => QuestionKind::MultipleChoice(body.options),
            QuestionType::Scale => QuestionKind::Scale,
            QuestionType::Scrambled => QuestionKind::Scrambled,
        };
        Self {
            prompt: body.prompt,
            kind,
            required: body.required,
        }
    }
}

/// Replaces the sign-up questions as a whole, so the organizer's form can always send all of
/// them. Questions that are the same as the ones the event has keep their IDs, and anything else
/// is refused once someone has signed up.
async fn replace_questions(
    State(pool): State<PgPool>,
    CurrentUser(account): CurrentUser,
    Path(id): Path<String>,
    WithRejection(Json(body), _): WithRejection<Json<QuestionsBody>, ApiError>,
) -> Result<Json<EventView>, ApiError> {
    let drafts: Vec<QuestionDraft> = body.questions.into_iter().map(Into::into).collect();
    let (event, ()) = change(&pool, id, &account.user, |event, now| {
        event.replace_questions(&account.user, drafts, now)
    })
    .await?;
    Ok(Json(EventView::of(&event, clock::now())))
}

//! Events and everything that happens to them.

use std::collections::{BTreeSet, HashMap, HashSet};

use chrono::{TimeDelta, Timelike};

use crate::question::MAX_QUESTIONS;
use crate::{
    Answers, CheckIn, DateTime, Error, EventInfo, Question, QuestionDraft, Registration,
    RegistrationId, RegistrationStatus, Result, SignUp, TicketOption, TicketOptionChange,
    TicketOptionId, User, UserId, text,
};

/// An event's ID.
#[derive(Debug, Clone, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct EventId(pub String);

/// The status that is stored. Finished is not: it follows from the clock, see [`Event::status_at`].
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum StoredStatus {
    Draft,
    Published,
    Cancelled,
}

/// Where an event is at a given time.
///
/// ```text
/// Draft     -> Published (publish, before it starts)
/// Published -> Cancelled (cancel, before it starts)
/// Published -> Finished  (its end time passes)
/// ```
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Status {
    /// Private to its organizers and the admins.
    Draft,
    /// Public. Sign-up is open between the opening time and the deadline.
    Published,
    /// Public, with sign-up closed and the registrations kept.
    Cancelled,
    /// Public, after the end time of a published event.
    Finished,
}

/// How spots are given out when there are more guests than spots. The organizer picks it per
/// event.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Default)]
pub enum Allocation {
    /// In order of arrival, after the order an organizer has saved.
    #[default]
    FirstComeFirstServed,
    /// Reliable guests move ahead of unreliable ones who signed up earlier, see [`crate::weight`].
    /// An order an organizer has saved still comes first.
    Weighted,
}

/// Everything about an event, as it is loaded and saved. Only [`Event`]'s methods change it, so
/// its rules hold.
#[derive(Debug, Clone)]
pub struct EventRecord {
    pub id: EventId,
    /// `None` if the user who created the event has deleted their account.
    pub poster: Option<UserId>,
    /// Everyone who can manage the event by name, the poster included. Members of the group named
    /// as its organizer can too, without being listed here.
    pub organizers: BTreeSet<UserId>,
    pub name: String,
    pub description: String,
    pub info: EventInfo,
    pub start: DateTime,
    pub end: DateTime,
    /// `None` means sign-up opens when the event is published.
    pub signup_opens: Option<DateTime>,
    pub signup_deadline: DateTime,
    /// `None` means there is no cap on attendees.
    pub capacity: Option<u32>,
    pub status: StoredStatus,
    pub allocation: Allocation,
    /// Whether subscribers have been told that sign-up opened. It is done once, even if sign-up
    /// closes and opens again.
    pub new_tickets_announced: bool,
    pub banner_id: Option<String>,
    /// In order of arrival.
    pub registrations: Vec<Registration>,
    /// In the order they were added. Empty means the event has the one price in its info.
    pub ticket_options: Vec<TicketOption>,
    /// In the order they are shown.
    pub questions: Vec<Question>,
}

/// What an organizer sets when creating or editing an event.
#[derive(Debug, Clone)]
pub struct EventDetails {
    pub name: String,
    pub description: String,
    pub info: EventInfo,
    pub ticket_options: Vec<TicketOptionChange>,
    pub start: DateTime,
    pub end: DateTime,
    pub capacity: Option<u32>,
    pub signup_opens: Option<DateTime>,
    /// `None` means sign-up stays open until the event starts.
    pub signup_deadline: Option<DateTime>,
    pub allocation: Allocation,
}

/// An event with its registrations, ticket options and questions, which change only through it,
/// so its rules hold over all of them. Methods that depend on the time take it as `now`.
#[derive(Debug, Clone)]
pub struct Event {
    record: EventRecord,
}

impl Event {
    /// Wraps an event that was loaded, trusting that it was saved from an [`Event`].
    #[must_use]
    pub fn from_record(record: EventRecord) -> Self {
        Self { record }
    }

    /// Everything about the event, to read or to save.
    #[must_use]
    pub fn record(&self) -> &EventRecord {
        &self.record
    }

    #[must_use]
    pub fn into_record(self) -> EventRecord {
        self.record
    }

    /// A new draft created by `poster`, who becomes its first organizer.
    pub fn create(
        id: EventId,
        poster: &User,
        details: EventDetails,
        now: DateTime,
    ) -> Result<Self> {
        if !poster.can_organize() {
            return Err(Error::OrganizersOnly);
        }
        let mut event = Self::from_record(EventRecord {
            id,
            poster: Some(poster.id.clone()),
            organizers: BTreeSet::from([poster.id.clone()]),
            name: String::new(),
            description: String::new(),
            info: details.info.clone(),
            start: details.start,
            end: details.end,
            signup_opens: None,
            signup_deadline: details.start,
            capacity: None,
            status: StoredStatus::Draft,
            allocation: Allocation::default(),
            new_tickets_announced: false,
            banner_id: None,
            registrations: Vec::new(),
            ticket_options: Vec::new(),
            questions: Vec::new(),
        });
        event.apply_details(poster, details, true, now)?;
        Ok(event)
    }

    /// Changes what the organizer sets. A raised capacity admits from the queue, and the
    /// admitted users are returned.
    pub fn update(
        &mut self,
        by: &User,
        details: EventDetails,
        now: DateTime,
    ) -> Result<Vec<UserId>> {
        self.require_manager(by)?;
        self.require_editable(now)?;
        self.apply_details(by, details, false, now)?;
        Ok(self.fill_spots())
    }

    /// Checks and applies the details. Naming a group as the organizer is checked when the event
    /// is new or the organizer changes, so a co-organizer outside the group can still edit it.
    fn apply_details(
        &mut self,
        by: &User,
        details: EventDetails,
        new: bool,
        now: DateTime,
    ) -> Result<()> {
        let name = text::required(&details.name, "Name")?;
        let info = details.info.normalized()?;
        let organizer_changed = new || info.organizer != self.record.info.organizer;
        if organizer_changed && !by.can_organize_as(&info.organizer) {
            return Err(Error::OrganizerNotYourGroup);
        }
        if details.end <= details.start {
            return Err(Error::EndNotAfterStart);
        }
        let deadline = details.signup_deadline.unwrap_or(details.start);
        if deadline > details.start {
            return Err(Error::DeadlineAfterStart);
        }
        if details.signup_opens.is_some_and(|opens| opens >= deadline) {
            return Err(Error::OpensNotBeforeDeadline);
        }
        if details
            .capacity
            .is_some_and(|capacity| capacity == 0 || (capacity as usize) < self.attendees().count())
        {
            return Err(Error::CapacityTooSmall);
        }
        if self.status_at(now) == Status::Published && details.start <= now {
            return Err(Error::StartInPast);
        }
        let ticket_options = self.changed_ticket_options(details.ticket_options)?;

        let record = &mut self.record;
        record.info = match ticket_options.iter().map(|option| option.price).min() {
            Some(lowest) => EventInfo {
                price: Some(lowest),
                ..info
            },
            None => info,
        };
        record.ticket_options = ticket_options;
        record.name = name;
        record.description = details.description;
        record.start = details.start;
        record.end = details.end;
        record.capacity = details.capacity;
        record.signup_opens = details.signup_opens;
        record.signup_deadline = deadline;
        record.allocation = details.allocation;
        Ok(())
    }

    /// The ticket options after the changes. Existing ones are matched by ID and changed in place,
    /// so the guests who chose them keep their choice. One that is left out can only go if
    /// nobody has chosen it.
    fn changed_ticket_options(
        &self,
        changes: Vec<TicketOptionChange>,
    ) -> Result<Vec<TicketOption>> {
        let kept: HashSet<TicketOptionId> = changes.iter().filter_map(|change| change.id).collect();
        for id in &kept {
            if !self.ticket_options().any(|option| option.id == Some(*id)) {
                return Err(Error::UnknownTicketOption);
            }
        }
        for option in &self.record.ticket_options {
            let removed = option.id.is_some_and(|id| !kept.contains(&id));
            let chosen = self.record.registrations.iter().any(|registration| {
                registration.ticket_option.is_some() && registration.ticket_option == option.id
            });
            if removed && chosen {
                return Err(Error::TicketOptionChosen(option.name.clone()));
            }
        }
        changes
            .into_iter()
            .map(|change| {
                Ok(TicketOption {
                    id: change.id,
                    name: text::required(&change.name, "Ticket name")?,
                    price: change.price,
                })
            })
            .collect()
    }

    /// Moves the sign-up deadline to now, in whole minutes like the times in the edit form, and
    /// drops an opening time that has not come yet.
    pub fn close_signup(&mut self, by: &User, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        self.require_editable(now)?;
        let deadline = now
            .with_second(0)
            .and_then(|time| time.with_nanosecond(0))
            .unwrap_or(now);
        if deadline > self.record.start {
            return Err(Error::DeadlineAfterStart);
        }
        if self
            .record
            .signup_opens
            .is_some_and(|opens| opens >= deadline)
        {
            self.record.signup_opens = None;
        }
        self.record.signup_deadline = deadline;
        Ok(())
    }

    /// Sets the banner's ID, or removes the banner with `None`. The server stores the image.
    pub fn change_banner(
        &mut self,
        by: &User,
        banner_id: Option<String>,
        now: DateTime,
    ) -> Result<()> {
        self.require_manager(by)?;
        self.require_editable(now)?;
        self.record.banner_id = banner_id;
        Ok(())
    }

    pub fn publish(&mut self, by: &User, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        if self.record.status != StoredStatus::Draft {
            return Err(Error::NotADraft);
        }
        if now >= self.record.start {
            return Err(Error::PublishAfterStart);
        }
        self.record.status = StoredStatus::Published;
        Ok(())
    }

    /// Closes sign-up and keeps the registrations.
    pub fn cancel(&mut self, by: &User, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        if self.status_at(now) != Status::Published || now >= self.record.start {
            return Err(Error::CannotCancel);
        }
        self.record.status = StoredStatus::Cancelled;
        Ok(())
    }

    /// Whether the viewer, `None` when nobody is logged in, may see the event. A draft is private
    /// to its organizers and the admins. Any other event has been published, so it is public,
    /// also once it is cancelled or finished.
    #[must_use]
    pub fn is_visible_to(&self, viewer: Option<&User>) -> bool {
        !self.is_draft() || viewer.is_some_and(|user| user.is_admin() || self.is_organized_by(user))
    }

    /// Whether the user may change the event and see who has signed up.
    #[must_use]
    pub fn is_managed_by(&self, user: &User) -> bool {
        user.is_admin() || (user.can_organize() && self.is_organized_by(user))
    }

    /// Whether the user is one of the event's organizers, by name or by being in the group named
    /// as its organizer. The group's members are not stored, so the access follows the group.
    #[must_use]
    pub fn is_organized_by(&self, user: &User) -> bool {
        self.record.organizers.contains(&user.id)
            || user.groups.contains(&self.record.info.organizer)
    }

    /// Lets another user manage the event. Adding someone who already can changes nothing.
    pub fn add_organizer(&mut self, by: &User, user: &User) -> Result<()> {
        self.require_manager(by)?;
        if !user.can_organize() {
            return Err(Error::NotAnOrganizer);
        }
        self.record.organizers.insert(user.id.clone());
        Ok(())
    }

    /// Takes the access away again. The event's creator always keeps it.
    pub fn remove_organizer(&mut self, by: &User, user: &UserId) -> Result<()> {
        self.require_manager(by)?;
        if self.record.poster.as_ref() == Some(user) {
            return Err(Error::CreatorCannotBeRemoved);
        }
        self.record.organizers.remove(user);
        Ok(())
    }

    /// Replaces the questions asked at sign-up, in the given order. Not possible once anyone has
    /// signed up, since their answers belong to the old questions. Giving the questions the event
    /// already has changes nothing, so a form that always sends them can be saved.
    pub fn replace_questions(
        &mut self,
        by: &User,
        drafts: Vec<QuestionDraft>,
        now: DateTime,
    ) -> Result<()> {
        self.require_manager(by)?;
        self.require_editable(now)?;
        if drafts.len() > MAX_QUESTIONS {
            return Err(Error::TooManyQuestions);
        }
        let questions = drafts
            .into_iter()
            .map(Question::new)
            .collect::<Result<Vec<_>>>()?;
        let unchanged = questions.len() == self.record.questions.len()
            && questions
                .iter()
                .zip(&self.record.questions)
                .all(|(new, old)| new.same_as(old));
        if unchanged {
            return Ok(());
        }
        if !self.record.registrations.is_empty() {
            return Err(Error::QuestionsLocked);
        }
        self.record.questions = questions;
        Ok(())
    }

    /// The event's status at `now`. A published event is finished from its end time on.
    #[must_use]
    pub fn status_at(&self, now: DateTime) -> Status {
        match self.record.status {
            StoredStatus::Draft => Status::Draft,
            StoredStatus::Cancelled => Status::Cancelled,
            StoredStatus::Published if now >= self.record.end => Status::Finished,
            StoredStatus::Published => Status::Published,
        }
    }

    /// Whether the event has never been published. Time does not change this.
    #[must_use]
    pub fn is_draft(&self) -> bool {
        self.record.status == StoredStatus::Draft
    }

    /// Whether people can sign up now: the event is published, sign-up has opened and the
    /// deadline has not passed.
    #[must_use]
    pub fn can_sign_up(&self, now: DateTime) -> bool {
        self.status_at(now) == Status::Published
            && self.record.signup_opens.is_none_or(|opens| now >= opens)
            && now < self.record.signup_deadline
    }

    /// Whether sign-up has not opened yet, so guests can ask to be told when it does.
    #[must_use]
    pub fn is_signup_upcoming(&self, now: DateTime) -> bool {
        self.status_at(now) == Status::Published
            && self.record.signup_opens.is_some_and(|opens| now < opens)
    }

    /// Whether guests can still ask to be told when sign-up opens.
    #[must_use]
    pub fn accepts_signup_reminder(&self, now: DateTime) -> bool {
        !self.record.new_tickets_announced && self.is_signup_upcoming(now)
    }

    /// True the first time it is called while sign-up is open, and false after that. The caller
    /// that gets true tells the subscribers.
    pub fn claim_new_tickets_announcement(&mut self, now: DateTime) -> bool {
        if self.record.new_tickets_announced || !self.can_sign_up(now) {
            return false;
        }
        self.record.new_tickets_announced = true;
        true
    }

    /// How many more guests can attend, or `None` if there is no cap.
    #[must_use]
    pub fn available_spots(&self) -> Option<u32> {
        let taken = u32::try_from(self.attendees().count()).unwrap_or(u32::MAX);
        self.record
            .capacity
            .map(|capacity| capacity.saturating_sub(taken))
    }

    /// Signs the guest up with their ticket and answers. They get a spot if there is one, and a
    /// place in the queue otherwise. Returns which.
    pub fn sign_up(&mut self, sign_up: SignUp, now: DateTime) -> Result<RegistrationStatus> {
        if !self.can_sign_up(now) {
            return Err(Error::SignupClosed);
        }
        if self.active_registration(&sign_up.guest).is_some() {
            return Err(Error::AlreadyRegistered);
        }
        let ticket_option = self.chosen_ticket_option(sign_up.ticket_option)?;
        let answers = self.checked_answers(sign_up.answers)?;
        self.record.registrations.push(Registration {
            id: None,
            user: sign_up.guest.clone(),
            status: RegistrationStatus::Queued,
            created_at: now,
            cancelled_at: None,
            priority: None,
            ticket_option,
            paid: false,
            checked_in_at: None,
            answers,
            weight: sign_up.weight,
        });
        self.fill_spots();
        Ok(self
            .active_registration(&sign_up.guest)
            .map_or(RegistrationStatus::Queued, |registration| {
                registration.status
            }))
    }

    fn chosen_ticket_option(
        &self,
        chosen: Option<TicketOptionId>,
    ) -> Result<Option<TicketOptionId>> {
        match (chosen, self.record.ticket_options.is_empty()) {
            (None, true) => Ok(None),
            (Some(_), true) => Err(Error::NoTicketOptions),
            (None, false) => Err(Error::TicketRequired),
            (Some(id), false) if self.ticket_options().any(|option| option.id == Some(id)) => {
                Ok(Some(id))
            }
            (Some(_), false) => Err(Error::UnknownTicketOption),
        }
    }

    /// Checks the answers against the questions and returns what is stored.
    fn checked_answers(
        &self,
        mut given: HashMap<crate::QuestionId, Vec<String>>,
    ) -> Result<Answers> {
        let mut answers = Answers::new();
        for question in &self.record.questions {
            let values = question
                .id
                .and_then(|id| given.remove(&id))
                .unwrap_or_default()
                .into_iter()
                .map(|value| value.trim().to_owned())
                .collect();
            let values = question.check(values)?;
            if let (Some(id), false) = (question.id, values.is_empty()) {
                answers.insert(id, values);
            }
        }
        if !given.is_empty() {
            return Err(Error::UnknownQuestion);
        }
        Ok(answers)
    }

    /// Marks whether a guest with a spot has paid. A no-show can still owe, or have paid, for
    /// their spot. Guests in the queue have nothing to pay yet.
    pub fn mark_paid(&mut self, by: &User, guest: &UserId, paid: bool) -> Result<()> {
        self.require_manager(by)?;
        let registration = self
            .registration_mut(guest, |status| {
                matches!(
                    status,
                    RegistrationStatus::Queued
                        | RegistrationStatus::Attending
                        | RegistrationStatus::NoShow
                )
            })
            .ok_or(Error::NotRegistered)?;
        if registration.status == RegistrationStatus::Queued {
            return Err(Error::QueuedCannotPay);
        }
        registration.paid = paid;
        Ok(())
    }

    /// Saves a new order for the queue. `expected` is the queue the organizer started from, so a
    /// queue that has changed since is not overwritten.
    pub fn reorder_queue(
        &mut self,
        by: &User,
        expected: &[RegistrationId],
        order: &[RegistrationId],
        now: DateTime,
    ) -> Result<()> {
        self.require_manager(by)?;
        self.require_open_signups(now)?;
        let current: Vec<_> = self
            .queue()
            .filter_map(|registration| registration.id)
            .collect();
        if current != expected {
            return Err(Error::QueueChanged);
        }
        let positions: HashMap<RegistrationId, u32> = order
            .iter()
            .zip(1..)
            .map(|(id, position)| (*id, position))
            .collect();
        if order.len() != current.len() || !current.iter().all(|id| positions.contains_key(id)) {
            return Err(Error::IncompleteQueueOrder);
        }
        for registration in &mut self.record.registrations {
            if let Some(position) = registration.id.and_then(|id| positions.get(&id)) {
                registration.priority = Some(*position);
            }
        }
        Ok(())
    }

    /// Cancels the guest's registration and keeps it as history. A freed spot goes to the next
    /// in the queue, and the admitted users are returned.
    pub fn cancel_signup(&mut self, guest: &UserId, now: DateTime) -> Result<Vec<UserId>> {
        self.require_open_signups(now)?;
        let registration = self
            .registration_mut(guest, |status| {
                matches!(
                    status,
                    RegistrationStatus::Queued | RegistrationStatus::Attending
                )
            })
            .ok_or(Error::NotRegistered)?;
        registration.status = RegistrationStatus::Cancelled;
        registration.cancelled_at = Some(now);
        Ok(self.fill_spots())
    }

    /// Marks an attendee as a no-show, after the event.
    pub fn mark_no_show(&mut self, by: &User, guest: &UserId, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        self.require_finished(now)?;
        let registration = self
            .registration_mut(guest, |status| status == RegistrationStatus::Attending)
            .ok_or(Error::NotAnAttendee)?;
        registration.status = RegistrationStatus::NoShow;
        registration.checked_in_at = None;
        Ok(())
    }

    /// Takes back a no-show mark, so the guest counts as an attendee again.
    pub fn undo_no_show(&mut self, by: &User, guest: &UserId, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        self.require_finished(now)?;
        let registration = self
            .registration_mut(guest, |status| status == RegistrationStatus::NoShow)
            .ok_or(Error::NotAnAttendee)?;
        registration.status = RegistrationStatus::Attending;
        Ok(())
    }

    /// Marks everyone with a spot who has not been checked in as a no-show. Refused if nobody has
    /// been checked in, since that most likely means attendance was never taken.
    pub fn mark_remaining_no_shows(&mut self, by: &User, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        self.require_finished(now)?;
        if !self
            .attendees()
            .any(|registration| registration.checked_in_at.is_some())
        {
            return Err(Error::NobodyCheckedIn);
        }
        for registration in &mut self.record.registrations {
            if registration.status == RegistrationStatus::Attending
                && registration.checked_in_at.is_none()
            {
                registration.status = RegistrationStatus::NoShow;
            }
        }
        Ok(())
    }

    /// Checks the guest in. Possible from an hour before the event starts, since doors often open
    /// early, and also after it has finished. Someone marked as a no-show becomes an attendee
    /// again. Someone already checked in stays as they are.
    pub fn check_in(&mut self, by: &User, guest: &UserId, now: DateTime) -> Result<CheckIn> {
        self.require_manager(by)?;
        self.require_check_in_open(now)?;
        let Some(registration) =
            self.registration_mut(guest, |status| status != RegistrationStatus::Cancelled)
        else {
            return Ok(CheckIn::NotSignedUp);
        };
        Ok(match (registration.status, registration.checked_in_at) {
            (RegistrationStatus::Queued, _) => CheckIn::Queued,
            (_, Some(_)) => CheckIn::AlreadyCheckedIn,
            (_, None) => {
                registration.status = RegistrationStatus::Attending;
                registration.checked_in_at = Some(now);
                CheckIn::CheckedIn
            }
        })
    }

    pub fn undo_check_in(&mut self, by: &User, guest: &UserId, now: DateTime) -> Result<()> {
        self.require_manager(by)?;
        self.require_check_in_open(now)?;
        let registration = self
            .registration_mut(guest, |status| status == RegistrationStatus::Attending)
            .ok_or(Error::NotAnAttendee)?;
        registration.checked_in_at = None;
        Ok(())
    }

    /// Removes everything that ties the user to the event, for when their account is deleted:
    /// their registrations, their access as an organizer and being its creator. Unlike
    /// [`Self::cancel_signup`] it works whatever the event's status, and leaves no history. A freed
    /// spot goes to the next in the queue, and the admitted users are returned.
    pub fn forget(&mut self, user: &UserId) -> Vec<UserId> {
        self.record
            .registrations
            .retain(|registration| &registration.user != user);
        self.record.organizers.remove(user);
        if self.record.poster.as_ref() == Some(user) {
            self.record.poster = None;
        }
        self.fill_spots()
    }

    pub fn ticket_options(&self) -> impl Iterator<Item = &TicketOption> {
        self.record.ticket_options.iter()
    }

    /// Everyone with a spot, in order of arrival.
    pub fn attendees(&self) -> impl Iterator<Item = &Registration> {
        self.with_status(RegistrationStatus::Attending)
    }

    /// Everyone marked as not having shown up, in order of arrival.
    pub fn no_shows(&self) -> impl Iterator<Item = &Registration> {
        self.with_status(RegistrationStatus::NoShow)
    }

    /// Everyone waiting, in the order they will be admitted: those an organizer has placed first,
    /// then the rest in order of arrival, or by score for a weighted event.
    pub fn queue(&self) -> impl Iterator<Item = &Registration> {
        let mut queued: Vec<(usize, &Registration)> = self
            .with_status(RegistrationStatus::Queued)
            .enumerate()
            .collect();
        let weighted = self.record.allocation == Allocation::Weighted;
        queued.sort_by_key(|(arrival, registration)| {
            let score = if weighted {
                *arrival + registration.weight as usize
            } else {
                *arrival
            };
            (registration.priority.unwrap_or(u32::MAX), score, *arrival)
        });
        queued.into_iter().map(|(_, registration)| registration)
    }

    /// The user's registration that holds a spot or a place in the queue, if any.
    #[must_use]
    pub fn active_registration(&self, user: &UserId) -> Option<&Registration> {
        self.record
            .registrations
            .iter()
            .find(|registration| registration.is_active() && &registration.user == user)
    }

    fn with_status(&self, status: RegistrationStatus) -> impl Iterator<Item = &Registration> {
        self.record
            .registrations
            .iter()
            .filter(move |registration| registration.status == status)
    }

    fn registration_mut(
        &mut self,
        user: &UserId,
        status: impl Fn(RegistrationStatus) -> bool,
    ) -> Option<&mut Registration> {
        self.record
            .registrations
            .iter_mut()
            .find(|registration| &registration.user == user && status(registration.status))
    }

    /// Admits from the front of the queue until the spots are filled, and returns who.
    fn fill_spots(&mut self) -> Vec<UserId> {
        let mut admitted = Vec::new();
        while self.available_spots().is_none_or(|spots| spots > 0) {
            let Some(next) = self
                .queue()
                .next()
                .map(|registration| registration.user.clone())
            else {
                break;
            };
            if let Some(registration) =
                self.registration_mut(&next, |status| status == RegistrationStatus::Queued)
            {
                registration.status = RegistrationStatus::Attending;
                registration.priority = None;
            }
            admitted.push(next);
        }
        admitted
    }

    fn require_manager(&self, user: &User) -> Result<()> {
        if self.is_managed_by(user) {
            Ok(())
        } else {
            Err(Error::ManagersOnly)
        }
    }

    /// Drafts can always be edited, published events until they start.
    fn require_editable(&self, now: DateTime) -> Result<()> {
        match self.status_at(now) {
            Status::Draft => Ok(()),
            Status::Published if now < self.record.start => Ok(()),
            _ => Err(Error::NotEditable),
        }
    }

    fn require_open_signups(&self, now: DateTime) -> Result<()> {
        if self.status_at(now) == Status::Published && now < self.record.start {
            Ok(())
        } else {
            Err(Error::SignupsLocked)
        }
    }

    fn require_finished(&self, now: DateTime) -> Result<()> {
        if self.status_at(now) == Status::Finished {
            Ok(())
        } else {
            Err(Error::NotFinished)
        }
    }

    /// Fails unless check-in is open: the event is published or finished, and starts within an
    /// hour or has started. Public so a scanned code that leads to nobody is still refused when
    /// check-in is closed.
    pub fn require_check_in_open(&self, now: DateTime) -> Result<()> {
        let held = matches!(self.status_at(now), Status::Published | Status::Finished);
        if held && now >= self.record.start - TimeDelta::hours(1) {
            Ok(())
        } else {
            Err(Error::CheckInClosed)
        }
    }
}

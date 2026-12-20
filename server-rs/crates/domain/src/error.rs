//! What the rules reject.

/// A change the rules do not allow. The message is shown to users.
#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error)]
pub enum Error {
    #[error("{0} must not be blank")]
    Blank(&'static str),
    #[error("{field} can be at most {max} characters")]
    TooLong { field: &'static str, max: usize },
    #[error("Event end date must be after the start date")]
    EndNotAfterStart,
    #[error("Signup deadline cannot be after the event starts")]
    DeadlineAfterStart,
    #[error("Signups must open before the signup deadline")]
    OpensNotBeforeDeadline,
    #[error("Capacity must be positive and fit all attendees")]
    CapacityTooSmall,
    #[error("A published event must start in the future")]
    StartInPast,
    #[error("Swish number must be 7 to 15 digits")]
    InvalidSwishNumber,
    #[error("Unknown ticket option")]
    UnknownTicketOption,
    #[error("The ticket \"{0}\" has been chosen, so it cannot be removed")]
    TicketOptionChosen(String),
    #[error("The event has no ticket options")]
    NoTicketOptions,
    #[error("Choose a ticket")]
    TicketRequired,
    #[error("Only organizers can organize events")]
    NotAnOrganizer,
    #[error("The event's creator cannot be removed")]
    CreatorCannotBeRemoved,
    #[error("An event can have at most {max} questions", max = crate::question::MAX_QUESTIONS)]
    TooManyQuestions,
    #[error("A choice question needs between 2 and {max} options", max = crate::question::MAX_OPTIONS)]
    OptionCount,
    #[error("The options of a question must be different")]
    DuplicateOptions,
    #[error("The answers include a question the event does not have")]
    UnknownQuestion,
    #[error("Answer the question \"{0}\"")]
    AnswerRequired(String),
    #[error("The answer to \"{0}\" must not be blank")]
    AnswerBlank(String),
    #[error("The answer to \"{0}\" is too long")]
    AnswerTooLong(String),
    #[error("Give one answer to \"{0}\"")]
    OneAnswer(String),
    #[error(
        "The answer to \"{0}\" must be {min} to {max}",
        min = crate::question::SCALE.start(),
        max = crate::question::SCALE.end()
    )]
    NotOnScale(String),
    #[error("Each option of \"{0}\" can only be chosen once")]
    OptionChosenTwice(String),
    #[error("The answer to \"{prompt}\" must be one of: {}", options.join(", "))]
    NotAnOption {
        prompt: String,
        options: Vec<String>,
    },
    #[error("User is already registered or queued")]
    AlreadyRegistered,
    #[error("User is not registered")]
    NotRegistered,
    #[error("User is not an attendee at this event")]
    NotAnAttendee,
    #[error("Only attending guests can be marked as paid")]
    QueuedCannotPay,
    #[error("Include every queued registration exactly once")]
    IncompleteQueueOrder,

    #[error("Only drafts and published events that have not started can be updated")]
    NotEditable,
    #[error("Only draft events can be published")]
    NotADraft,
    #[error("An event must start in the future to be published")]
    PublishAfterStart,
    #[error("Only published events can be cancelled before they start")]
    CannotCancel,
    #[error("Signups are closed for this event")]
    SignupClosed,
    #[error("The questions cannot change after people have signed up for the event")]
    QuestionsLocked,
    #[error("Signups can only be changed before the event starts")]
    SignupsLocked,
    #[error("No-shows can only be marked after the event has finished")]
    NotFinished,
    #[error("Nobody has been checked in at this event")]
    NobodyCheckedIn,
    #[error("Attendees can only be checked in from an hour before the event starts")]
    CheckInClosed,
    #[error("The queue has changed")]
    QueueChanged,

    #[error("Only organizers can do this")]
    OrganizersOnly,
    #[error("Only the event's organizer or an admin can do this")]
    ManagersOnly,
    #[error("The organizer has to be one of your groups")]
    OrganizerNotYourGroup,
}

/// What kind of problem an [`Error`] is, so the server can answer with the right status.
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ErrorKind {
    /// The input is wrong, whatever the state.
    Invalid,
    /// The input is fine, but the event's state does not allow it now.
    Conflict,
    /// The user may not do this.
    Forbidden,
}

impl Error {
    #[must_use]
    pub fn kind(&self) -> ErrorKind {
        match self {
            Self::NotEditable
            | Self::NotADraft
            | Self::PublishAfterStart
            | Self::CannotCancel
            | Self::SignupClosed
            | Self::QuestionsLocked
            | Self::SignupsLocked
            | Self::NotFinished
            | Self::NobodyCheckedIn
            | Self::CheckInClosed
            | Self::QueueChanged => ErrorKind::Conflict,
            Self::OrganizersOnly | Self::ManagersOnly | Self::OrganizerNotYourGroup => {
                ErrorKind::Forbidden
            }
            _ => ErrorKind::Invalid,
        }
    }
}

pub type Result<T> = std::result::Result<T, Error>;

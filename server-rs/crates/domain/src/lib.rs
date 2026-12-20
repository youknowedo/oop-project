//! The rules of commit: events, sign-ups, the queue, sign-up questions and check-in.
//!
//! Nothing here does I/O or reads the clock. Times are Swedish wall-clock times passed in by the
//! caller, so the rules can be used and tested with any time. Loading and saving is the server's
//! job: it turns rows into an [`EventRecord`], makes an [`Event`] of it with
//! [`Event::from_record`], changes it only through its methods, and saves what
//! [`Event::record`] holds.

mod check_in;
mod error;
mod event;
mod info;
mod question;
mod registration;
mod text;
mod ticket;
mod user;

pub use check_in::{CheckIn, KarappCode};
pub use error::{Error, ErrorKind, Result};
pub use event::{Allocation, Event, EventDetails, EventId, EventRecord, Status, StoredStatus};
pub use info::{Category, EventInfo};
pub use question::{Question, QuestionDraft, QuestionId, QuestionKind};
pub use registration::{
    Answers, PastOutcome, Registration, RegistrationId, RegistrationStatus, SignUp, weight,
};
pub use ticket::{TicketOption, TicketOptionChange, TicketOptionId};
pub use user::{Authority, Role, User, UserId};

/// A Swedish wall-clock time, as the events' times are stored.
pub type DateTime = chrono::NaiveDateTime;

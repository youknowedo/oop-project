//! Who is acting, as far as the rules need to know.

use std::collections::BTreeSet;

/// A user's ID, which is Gamma's `sub` (or the name of a dev user).
#[derive(Debug, Clone, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct UserId(pub String);

/// What a user may do beyond signing up for events. Handed out in Gamma.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub enum Authority {
    Organizer,
    /// Everything an organizer can, and managing every event.
    Admin,
}

/// The highest of a user's authorities.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub enum Role {
    Student,
    Organizer,
    Admin,
}

/// A user, with what decides what they may do: their authorities and their super groups in Gamma.
#[derive(Debug, Clone)]
pub struct User {
    pub id: UserId,
    pub authorities: BTreeSet<Authority>,
    pub groups: BTreeSet<String>,
}

impl User {
    #[must_use]
    pub fn role(&self) -> Role {
        if self.authorities.contains(&Authority::Admin) {
            Role::Admin
        } else if self.authorities.contains(&Authority::Organizer) {
            Role::Organizer
        } else {
            Role::Student
        }
    }

    #[must_use]
    pub fn is_admin(&self) -> bool {
        self.role() == Role::Admin
    }

    /// Whether the user may create events and manage their own: an organizer, an admin, or
    /// anyone in a super group.
    #[must_use]
    pub fn can_organize(&self) -> bool {
        self.role() != Role::Student || !self.groups.is_empty()
    }

    /// Whether the user may name `organizer` as an event's organizer. Organizers and admins may
    /// write anything, while someone who organizes through their groups has to pick one of them.
    #[must_use]
    pub fn can_organize_as(&self, organizer: &str) -> bool {
        self.role() != Role::Student || self.groups.contains(organizer)
    }
}

//! Ticket options.

/// A ticket option's ID, given by the database.
#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Hash)]
pub struct TicketOptionId(pub i64);

/// One kind of ticket for an event, for example "With alcohol", with its price in whole kronor.
#[derive(Debug, Clone, PartialEq, Eq)]
pub struct TicketOption {
    /// `None` until it is saved.
    pub id: Option<TicketOptionId>,
    pub name: String,
    pub price: u32,
}

/// A ticket option as an organizer sends it when saving an event: an existing one by its ID,
/// renamed or repriced, or a new one without an ID.
#[derive(Debug, Clone)]
pub struct TicketOptionChange {
    pub id: Option<TicketOptionId>,
    pub name: String,
    pub price: u32,
}

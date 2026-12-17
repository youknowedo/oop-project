-- Null means the event has no cap on attendees.
alter table events alter column capacity drop not null;

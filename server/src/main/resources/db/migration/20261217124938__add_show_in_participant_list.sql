-- Whether the attendee's nick is shown to other logged-in users on the event page. They can opt out
-- per event.
alter table registrations add column show_in_list boolean not null default true;

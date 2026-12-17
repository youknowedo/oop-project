-- Whether the user's nick is shown to other logged-in users in the participant lists of events they
-- attend. They can opt out on their profile.
alter table users add column show_in_participant_lists boolean not null default true;

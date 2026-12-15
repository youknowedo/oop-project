-- When the user accepted how their personal data is handled. Null until they have, which is also
-- the case for every user who existed before the consent step. They are asked at their next visit.
alter table users add column consented_at timestamp(6) with time zone;

-- Deleting an account removes the user as an event's creator. The event itself stays, since it is
-- not personal data and other people have signed up for it. An event without a creator can only be
-- managed by admins, unless it has other organizers.
alter table events alter column poster_id drop not null;

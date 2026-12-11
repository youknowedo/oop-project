alter table users add column nick text;

-- Names stored from Gamma so far look like: First 'nick' Last. Split them, so users who have not
-- logged in again are right too. Other users get their name as their nick.
update users
set nick = coalesce(substring(name from ' ''(.+)'' '), name),
    name = regexp_replace(name, ' ''.+'' ', ' ');

alter table users alter column nick set not null;

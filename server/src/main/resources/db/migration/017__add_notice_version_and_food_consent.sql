-- Which version of the privacy notice the user has read and accepted, next to consented_at (when).
-- Raising the version in PrivacyNotice asks everyone to accept again.
alter table users add column notice_version integer;
update users set notice_version = 1 where consented_at is not null;

-- Food preferences can reveal health or religion, so they need the user's own explicit consent,
-- separate from the notice. Preferences saved before there was a way to give it are removed, and
-- the users can enter them again.
alter table users add column food_consented_at timestamp(6) with time zone;
delete from user_food_preferences;

-- When signups open. Null means they open as soon as the event is published.
alter table events add column signup_opens timestamp(6);

alter table events add column new_tickets_announced boolean not null default false;

-- Events whose signups opened before this existed are not announced after the fact. Event times
-- are Swedish wall-clock times.
update events
set new_tickets_announced = true
where status <> 'DRAFT'
  and (signup_opens is null or signup_opens <= now() at time zone 'Europe/Stockholm');

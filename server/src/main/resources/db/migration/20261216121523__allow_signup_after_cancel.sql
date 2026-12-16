alter table registrations
    drop constraint registrations_event_id_user_id_key;

create unique index registrations_active_event_user_key
    on registrations (event_id, user_id)
    where status in ('QUEUED', 'ATTENDING');
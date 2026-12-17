alter table registrations
    drop constraint registrations_status_check;

alter table registrations
    add constraint registrations_status_check
    check (status in ('QUEUED', 'ATTENDING', 'CANCELLED', 'NO_SHOW'));

alter table registrations
    add column cancelled_at timestamp(6),
    add column created_at timestamp(6) not null default current_timestamp;

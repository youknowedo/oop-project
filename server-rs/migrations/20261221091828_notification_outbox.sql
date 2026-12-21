-- The notifications that are waiting to be mailed. A route inserts them in the same transaction as
-- the change they report, and the server's worker mails them afterwards, retrying with a longer
-- wait after each failure. The recipient's address is looked up when the mail is sent.
create table notification_outbox (
    id bigint generated always as identity primary key,
    kind text not null,
    user_id varchar(255) not null references users(id) on delete cascade,
    subject text not null,
    body text not null,
    created_at timestamptz not null default now(),
    attempts integer not null default 0,
    next_attempt_at timestamptz not null default now(),
    sent_at timestamptz,
    last_error text
);

create index notification_outbox_due on notification_outbox (next_attempt_at) where sent_at is null;
create index notification_outbox_by_user on notification_outbox (user_id);

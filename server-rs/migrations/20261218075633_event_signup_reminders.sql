-- A global opt-in does not identify any individual event.
delete from notification_subscriptions;

alter table notification_subscriptions
    drop column notification_type,
    add column event_id varchar(255) not null references events(id) on delete cascade;

alter table notification_subscriptions add primary key (event_id, user_id);
create index notification_subscriptions_by_user on notification_subscriptions (user_id);

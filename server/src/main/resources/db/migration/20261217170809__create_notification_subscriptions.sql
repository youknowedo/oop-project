create table notification_subscriptions (
    user_id varchar(255) not null references users(id) on delete cascade,
    notification_type varchar(64) not null,
    primary key (user_id, notification_type)
);

create index notification_subscriptions_by_type
    on notification_subscriptions (notification_type, user_id);

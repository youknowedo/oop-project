-- The users who can see and change an event. events.poster_id stays as the one who created it, who
-- is always one of them.
create table event_organizers (
    event_id varchar(255) not null,
    user_id varchar(255) not null,
    primary key (event_id, user_id),
    constraint event_organizers_event_id_fkey foreign key (event_id) references events,
    constraint event_organizers_user_id_fkey foreign key (user_id) references users
);

insert into event_organizers (event_id, user_id)
select id, poster_id from events;

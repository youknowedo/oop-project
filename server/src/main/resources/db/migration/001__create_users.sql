create table users (
    id varchar(255) not null,
    name text not null,
    role varchar(255) not null check (role in ('STUDENT', 'ORGANIZER')),
    primary key (id)
);

create table user_food_preferences (
    user_id varchar(255) not null,
    position integer not null check (position >= 0),
    food_preference text not null,
    primary key (user_id, position)
);

alter table user_food_preferences
    add constraint user_food_preferences_user_id_fkey
    foreign key (user_id)
    references users;

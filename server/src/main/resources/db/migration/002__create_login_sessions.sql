create table login_sessions (
    token_hash varchar(64) not null,
    user_id varchar(255) not null,
    expires_at timestamp(6) with time zone not null,
    primary key (token_hash)
);

alter table login_sessions
    add constraint login_sessions_user_id_fkey
    foreign key (user_id)
    references users;

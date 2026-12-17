-- Admins and organizers are handed out as authorities in Gamma, fetched at login. The roles set
-- before this are copied over, so nobody loses access before their authorities are first fetched.
create table user_authorities (
    user_id text not null constraint user_authorities_user_id_fkey references users (id),
    authority varchar(255) not null check (authority in ('ORGANIZER', 'ADMIN')),
    primary key (user_id, authority)
);

insert into user_authorities (user_id, authority)
select id, role from users where role in ('ORGANIZER', 'ADMIN');

alter table users drop column role;

-- The names of the groups a user is in according to Gamma, fetched at login. Being in a group lets
-- the user organize events, as one of those groups.
create table user_groups (
    user_id text not null constraint user_groups_user_id_fkey references users (id),
    group_name text not null,
    primary key (user_id, group_name)
);

create table event_banners (
    id varchar(255) not null,
    content_type varchar(255) not null,
    data bytea not null,
    primary key (id)
);

alter table events
    add column banner_id varchar(255);

alter table events
    add constraint events_banner_id_fkey
    foreign key (banner_id)
    references event_banners;

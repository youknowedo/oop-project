alter table events
  add column allocation_strategy varchar(32) not null default 'FIRST_COME_FIRST_SERVED';

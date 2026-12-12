-- A null price means the price is not decided yet. 0 still means a free event.
alter table events alter column price drop not null;

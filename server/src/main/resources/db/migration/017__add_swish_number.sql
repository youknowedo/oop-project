-- The Swish number guests pay to, digits only. Lets the site link straight into Swish with the
-- amount and message filled in. Null when the event has none.
alter table events add column swish_number varchar(15);

-- Unranked registrations follow the saved queue in their original sign-up order.
alter table registrations add column priority integer check (priority > 0);

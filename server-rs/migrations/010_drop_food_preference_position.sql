-- A user's food preferences are a set, so the order (position) is not kept.
-- Remove repeats first, keeping the earliest, since the preference itself becomes part of the key.
delete from user_food_preferences a
    using user_food_preferences b
    where a.user_id = b.user_id
      and a.food_preference = b.food_preference
      and a.position > b.position;

-- Dropping the column also drops the old key (user_id, position).
alter table user_food_preferences drop column position;
alter table user_food_preferences add primary key (user_id, food_preference);

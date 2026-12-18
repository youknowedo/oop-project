-- Demo data for pull request previews, loaded by start.sh after the migrations. It is not a Flyway
-- migration, so it never reaches a real database. A PR that changes the schema may have to update
-- it, or its preview fails to start.

-- Times are Swedish wall-clock times, and relative to the deploy so the events stay current.
set timezone = 'Europe/Stockholm';

-- organizer, student and admin are the dev login's users, which the server may already have added. The
-- others only fill up the sign-up lists.
insert into users (id, name, nick) values
    ('organizer', 'Olivia Organizer', 'Olivia'),
    ('student', 'Sam Student', 'Sam'),
    ('admin', 'Ada Admin', 'Ada'),
    ('seed-alex', 'Alex Andersson', 'Alex'),
    ('seed-kim', 'Kim Karlsson', 'Kim'),
    ('seed-robin', 'Robin Berg', 'Robin'),
    ('seed-charlie', 'Charlie Lund', 'Charlie'),
    ('seed-noor', 'Noor Haddad', 'Noor')
on conflict (id) do nothing;

insert into user_authorities (user_id, authority) values
    ('organizer', 'ORGANIZER'),
    ('admin', 'ADMIN')
on conflict do nothing;

-- Chalmers IDs, which check-in matches kårapp QR codes against. Noor has none, like a user who has not
-- logged in since we started storing them.
update users set cid = replace(id, 'seed-', '') where id <> 'seed-noor';

insert into user_food_preferences (user_id, food_preference) values
    ('student', 'Vegetarian'),
    ('seed-kim', 'Glutenfri'),
    ('seed-noor', 'Vegan'),
    ('seed-noor', 'Nötallergi');

-- Preferences are only allowed for users who have consented to them.
update users set food_consented_at = now() where id in ('student', 'seed-kim', 'seed-noor');

-- day is the number of days from today, negative for the past.
insert into events (
    id, poster_id, name, summary, description, category, location, organizer, price, dress_code,
    includes_food, start_date, end_date, signup_deadline, capacity, status)
select
    id, 'organizer', name, summary, description, category, location, organizer, price, dress_code,
    includes_food,
    current_date + day + starts,
    current_date + day + starts + length,
    current_date + deadline_day + time '23:59',
    capacity, status
from (values
    ('seed-pub', 'Torsdagspub', 'Häng, billig dricka och brädspel i Hubben.',
        E'Kom förbi efter sista föreläsningen.\nVi har brädspel, musik och alkoholfria alternativ.',
        'PUB', 'Hubben', 'P.R.I.T.', 0, '', false,
        3, time '17:00', interval '6 hours', 2, 60, 'PUBLISHED'),
    ('seed-sittning', 'Vintersittning', 'Trerätters, sånger och spex.',
        E'En klassisk sittning med trerätters middag.\nMeddela specialkost i din profil.\nEftersläpp till sent.',
        'SITTNING', 'Gasquen', 'sexIT', 250, 'Kavaj', true,
        10, time '18:00', interval '7 hours', 7, 4, 'PUBLISHED'),
    ('seed-study', 'Tentaplugg med fika', 'Plugga tillsammans inför tentan.',
        'Äldre studenter hjälper till med gamla tentor. Vi bjuder på kaffe och bullar.',
        'STUDY_LIFE', 'EDIT-rummet', 'studIT', 0, '', true,
        5, time '10:00', interval '6 hours', 4, 3, 'PUBLISHED'),
    ('seed-closed', 'Gokartkväll', 'Anmälan har stängt, men eventet har inte börjat.',
        'Vi kör tre heat och en final. Samling utanför Kårhuset.',
        'STUDY_LIFE', 'Kårhuset', 'FritIT', 150, 'Oömma kläder', false,
        2, time '18:30', interval '3 hours', -1, 20, 'PUBLISHED'),
    ('seed-draft', 'Vårbal (utkast)', 'Ett opublicerat utkast som bara arrangören ser.',
        'Program och lokal är inte helt klara.',
        'SITTNING', 'Wijkanders', 'sexIT', 400, 'Frack eller balklänning', true,
        90, time '17:00', interval '8 hours', 80, 120, 'DRAFT'),
    ('seed-cancelled', 'Utomhusbio', 'Inställt på grund av vädret.',
        'Filmkväll under bar himmel.',
        'PUB', 'Johannebergsplatsen', 'digIT', 40, 'Varma kläder', false,
        14, time '19:00', interval '3 hours', 12, 50, 'CANCELLED'),
    ('seed-finished', 'Välkomstsittning', 'Sittningen för de nya studenterna.',
        'Tack till alla som kom!',
        'SITTNING', 'Gasquen', 'sexIT', 200, 'Overall', true,
        -30, time '17:30', interval '6 hours', -37, 100, 'FINISHED')
) as event (
    id, name, summary, description, category, location, organizer, price, dress_code,
    includes_food, day, starts, length, deadline_day, capacity, status);

insert into event_organizers (event_id, user_id)
select id, poster_id from events;

-- The order of the rows is the order of the queue. Only a full event may have anyone queued.
insert into registrations (event_id, user_id, status) values
    ('seed-pub', 'student', 'ATTENDING'),
    ('seed-pub', 'seed-alex', 'ATTENDING'),
    ('seed-pub', 'seed-kim', 'ATTENDING'),
    -- Full, with the dev student second in the queue.
    ('seed-sittning', 'seed-alex', 'ATTENDING'),
    ('seed-sittning', 'seed-kim', 'ATTENDING'),
    ('seed-sittning', 'seed-robin', 'ATTENDING'),
    ('seed-sittning', 'seed-charlie', 'ATTENDING'),
    ('seed-sittning', 'seed-noor', 'QUEUED'),
    ('seed-sittning', 'student', 'QUEUED'),
    -- One spot left.
    ('seed-study', 'seed-robin', 'ATTENDING'),
    ('seed-study', 'seed-noor', 'ATTENDING'),
    ('seed-closed', 'seed-alex', 'ATTENDING'),
    ('seed-closed', 'seed-charlie', 'ATTENDING'),
    ('seed-finished', 'student', 'ATTENDING'),
    ('seed-finished', 'seed-kim', 'ATTENDING');

-- Questions on the sittning, and answers from two of its attendees.
insert into signup_questions (event_id, position, prompt, type, required) values
    ('seed-sittning', 0, 'Vem vill du sitta bredvid?', 'TEXT', false),
    ('seed-sittning', 1, 'Vad vill du dricka?', 'SINGLE_CHOICE', true),
    ('seed-sittning', 2, 'Vilka sånger vill du sjunga?', 'MULTIPLE_CHOICE', false),
    ('seed-sittning', 3, 'Hur taggad är du?', 'SCALE', true);

insert into signup_question_options (question_id, position, label)
select id, option.position, option.label
from signup_questions
cross join lateral (values (0, 'Öl'), (1, 'Vin'), (2, 'Alkoholfritt')) as option(position, label)
where event_id = 'seed-sittning' and prompt = 'Vad vill du dricka?'
union all
select id, option.position, option.label
from signup_questions
cross join lateral (values (0, 'Helan går'), (1, 'Snapsvisor'), (2, 'Spexlåtar')) as option(position, label)
where event_id = 'seed-sittning' and prompt = 'Vilka sånger vill du sjunga?';

insert into signup_answers (registration_id, question_id, value)
select r.id, q.id, answer.value
from registrations r
join signup_questions q on q.event_id = r.event_id
join (values
    ('seed-alex', 'Vem vill du sitta bredvid?', 'Kim'),
    ('seed-alex', 'Vad vill du dricka?', 'Öl'),
    ('seed-alex', 'Vilka sånger vill du sjunga?', 'Helan går'),
    ('seed-alex', 'Vilka sånger vill du sjunga?', 'Spexlåtar'),
    ('seed-alex', 'Hur taggad är du?', '5'),
    ('seed-kim', 'Vad vill du dricka?', 'Alkoholfritt'),
    ('seed-kim', 'Hur taggad är du?', '3')
) as answer(user_id, prompt, value) on answer.user_id = r.user_id and answer.prompt = q.prompt
where r.event_id = 'seed-sittning';

-- An open event with room and no sign-ups, with one question of each type, required and optional,
-- for trying the sign-up form. A draft with questions is there for trying the editor.
insert into events (
    id, poster_id, name, summary, description, category, location, organizer, price, dress_code,
    includes_food, start_date, end_date, signup_deadline, capacity, status)
select
    id, 'organizer', name, 'Ett event med frågor att svara på vid anmälan.', 'Testa anmälan med egna frågor.',
    'PUB', 'Hubben', 'P.R.I.T.', 0, '', false,
    current_date + 14 + time '18:00', current_date + 14 + time '22:00',
    current_date + 13 + time '23:59', 30, status
from (values
    ('seed-quiz', 'Frågekväll', 'PUBLISHED'),
    ('seed-quiz-draft', 'Frågekväll (utkast)', 'DRAFT')
) as event(id, name, status);

insert into event_organizers (event_id, user_id) values
    ('seed-quiz', 'organizer'),
    ('seed-quiz-draft', 'organizer')
on conflict do nothing;

insert into signup_questions (event_id, position, prompt, type, required)
select event.id, question.position, question.prompt, question.type, question.required
from (values ('seed-quiz'), ('seed-quiz-draft')) as event(id)
cross join (values
    (0, 'Vad heter ditt lag?', 'TEXT', true),
    (1, 'Något vi borde veta? (allergier, hörsel…)', 'TEXT', false),
    (2, 'Vilken kategori är du bäst på?', 'SINGLE_CHOICE', true),
    (3, 'Vilka dagar kan du hjälpa till att bygga upp?', 'MULTIPLE_CHOICE', false),
    (4, 'Hur bra är du på frågesport?', 'SCALE', true),
    (5, 'Skriv ditt lags hemliga lösenord', 'SCRAMBLED', true)
) as question(position, prompt, type, required);

insert into signup_question_options (question_id, position, label)
select q.id, option.position, option.label
from signup_questions q
join (values
    ('Vilken kategori är du bäst på?', 0, 'Historia'),
    ('Vilken kategori är du bäst på?', 1, 'Musik'),
    ('Vilken kategori är du bäst på?', 2, 'Film'),
    ('Vilken kategori är du bäst på?', 3, 'Data'),
    ('Vilka dagar kan du hjälpa till att bygga upp?', 0, 'Måndag'),
    ('Vilka dagar kan du hjälpa till att bygga upp?', 1, 'Tisdag'),
    ('Vilka dagar kan du hjälpa till att bygga upp?', 2, 'Onsdag')
) as option(prompt, position, label) on option.prompt = q.prompt
where q.event_id in ('seed-quiz', 'seed-quiz-draft');

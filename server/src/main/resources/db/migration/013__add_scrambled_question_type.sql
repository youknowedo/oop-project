-- Adds the scrambled question type, where the answer is picked one letter at a time.
alter table signup_questions drop constraint signup_questions_type_check;
alter table signup_questions add constraint signup_questions_type_check
    check (type in ('TEXT', 'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'SCALE', 'SCRAMBLED'));

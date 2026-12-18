-- Review M08 (2026-12-18): get_daily_set_of_item (H3) and mark_read marking feed rows read (M1).
begin;
select plan(6);

select tests.create_user('fr-a@example.test', 'Ada') as a \gset
select tests.create_user('fr-b@example.test', 'Ben') as b \gset
select tests.create_user('fr-c@example.test', 'Cem') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset

select tests.authenticate_as(:'a');
select public.get_today_set() as today \gset
select tests.clear_auth();

select (:'today'::jsonb -> 'items' -> 0 ->> 'item_id') as item \gset
select (:'today'::jsonb ->> 'set_id') as setid \gset
select (:'today'::jsonb -> 'items' -> 0 ->> 'question_id') as qid \gset
-- Ada has answered the question, so she may read its thread (the reveal rule)
insert into public.answers (couple_id, set_id, question_id, user_id, choice) values (:'cpl', :'setid'::uuid, :'qid'::uuid, :'a', 0);

-- H3
select tests.authenticate_as(:'b');
select is((public.get_daily_set_of_item(:'item'::uuid) ->> 'set_id'), :'setid', 'a partner gets the set of an item by id');
select ok(jsonb_array_length(public.get_daily_set_of_item(:'item'::uuid) -> 'items') > 0, 'the set holds its items');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select throws_ok(format($$select public.get_daily_set_of_item(%L)$$, :'item'), 'P0001', 'FLOVE:NOT_PAIRED',
  'an unpaired user cannot fetch the item');
select tests.clear_auth();

-- M1
insert into public.feed_events (id, couple_id, actor_id, type, subject_type, subject_id, day, payload) values
  ('00000000-0000-0000-0000-00000000e001', :'cpl', :'b', 'question_answered', 'question', :'item'::uuid, current_date, '{}'),
  ('00000000-0000-0000-0000-00000000e002', :'cpl', :'b', 'thread_message', 'question', :'item'::uuid, current_date, '{}'),
  ('00000000-0000-0000-0000-00000000e003', :'cpl', :'b', 'paired', null, null, current_date, '{}');

select tests.authenticate_as(:'a');
select public.mark_read('question', :'item'::uuid);
select is((select count(*)::int from public.feed_reads where user_id = :'a'), 2, 'mark_read marks the answer and the message rows read');
select is((select count(*)::int from public.feed_reads where event_id = '00000000-0000-0000-0000-00000000e003'), 0,
  'rows about other subjects stay unread');
select public.mark_read('question', :'item'::uuid);
select is((select count(*)::int from public.feed_reads where user_id = :'a'), 2, 'marking again adds nothing');
select tests.clear_auth();

select * from finish();
rollback;

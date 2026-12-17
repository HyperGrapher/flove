-- M05: daily questions, reveal rule, threads.
begin;
select plan(47);

select tests.create_user('qa@example.test', 'Ann') as a \gset
select tests.create_user('qb@example.test', 'Ben') as b \gset
select tests.create_user('qc@example.test', 'Cy') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset
update public.profiles set locale = 'de' where id = :'b';

-- Catalog ----------------------------------------------------------------------------------------------------------
select cmp_ok((select count(*)::int from public.questions where active), '>=', 600, 'the catalog has 600+ questions');
select is((select count(distinct kind)::int from public.questions), 4, 'with all four kinds');
select is((select count(*)::int from public.question_texts where locale in ('en', 'de')), (select count(*)::int * 2 from public.questions), 'each in English and German');
select is((select count(*)::int from public.question_texts t join public.questions q on q.id = t.question_id
           where q.kind in ('guess', 'pick_one') and array_length(t.options, 1) not between 2 and 4), 0, 'choice questions have 2 to 4 options');
select tests.authenticate_as(:'a');
select throws_ok($$select * from public.questions$$, '42501', null, 'the catalog is not readable through the API');
select tests.clear_auth();

-- Today's set -------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'c');
select throws_ok($$select public.get_today_set()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'unpaired users have no set');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select public.get_today_set() as ta \gset
select tests.clear_auth();
select tests.authenticate_as(:'b');
select public.get_today_set() as tb \gset
select tests.clear_auth();

select is((:'ta'::jsonb ->> 'set_id'), (:'tb'::jsonb ->> 'set_id'), 'both partners get the same set');
select is(jsonb_array_length(:'ta'::jsonb -> 'items'), 4, 'four questions');
select is((select count(distinct i ->> 'kind')::int from jsonb_array_elements(:'ta'::jsonb -> 'items') i), 4, 'one of each kind');
select is((select string_agg(i ->> 'kind', ',' order by (i ->> 'position')::int) from jsonb_array_elements(:'ta'::jsonb -> 'items') i),
          'guess,pick_one,yes_no,write', 'in the order guess, pick one, yes/no, write');
select is((select i ->> 'prompt' from jsonb_array_elements(:'ta'::jsonb -> 'items') i where i ->> 'position' = '1') <>
          (select i ->> 'prompt' from jsonb_array_elements(:'tb'::jsonb -> 'items') i where i ->> 'position' = '1'), true,
          'each partner reads the prompt in their own language');
select is((select count(*)::int from public.daily_sets where couple_id = :'cpl'), 1, 'one set per couple day');

-- A missing German text falls back to English
delete from public.question_texts where locale = 'de' and question_id = (:'ta'::jsonb -> 'items' -> 0 ->> 'question_id')::uuid;
select tests.authenticate_as(:'b');
select is((select i ->> 'prompt' from jsonb_array_elements(public.get_today_set() -> 'items') i where i ->> 'position' = '1'),
          (select i ->> 'prompt' from jsonb_array_elements(:'ta'::jsonb -> 'items') i where i ->> 'position' = '1'),
          'a missing German text falls back to English');
select tests.clear_auth();

-- No repeats until the catalog is used up: ten sets use 40 different questions
delete from public.daily_sets where couple_id = :'cpl';
insert into public.daily_sets (couple_id, day) select :'cpl', current_date - 20 - g from generate_series(1, 10) g;
select private.fill_daily_set(:'cpl', s.id, false) from public.daily_sets s where s.couple_id = :'cpl' order by s.day;
select is((select count(distinct i.question_id)::int from public.daily_set_items i join public.daily_sets s on s.id = i.set_id
           where s.couple_id = :'cpl'), 40, 'ten sets use all 40 questions without a repeat');
select tests.authenticate_as(:'a');
select is(jsonb_array_length(public.get_today_set() -> 'items'), 4, 'after the catalog is used up a new set still has four questions');
select tests.clear_auth();

-- Premium questions only for premium couples
insert into public.questions (key, category, depth, kind, premium) values ('prem_only', 'deep-dreams', 3, 'write', true);
insert into public.question_texts (question_id, locale, prompt) select id, 'en', 'Premium?' from public.questions where key = 'prem_only';
delete from public.daily_sets where couple_id = :'cpl';
select tests.authenticate_as(:'a');
select is((select count(*)::int from jsonb_array_elements(public.get_today_set() -> 'items') i where i ->> 'key' = 'prem_only'), 0,
          'free couples never get premium questions');
select tests.clear_auth();
delete from public.daily_sets where couple_id = :'cpl';
update public.couples set premium_source = 'test' where id = :'cpl';
update public.questions set active = false where kind = 'write' and key <> 'prem_only';
select tests.authenticate_as(:'a');
select is((select count(*)::int from jsonb_array_elements(public.get_today_set() -> 'items') i where i ->> 'key' = 'prem_only'), 1,
          'premium couples can get them');
select tests.clear_auth();
update public.couples set premium_source = 'none' where id = :'cpl';
update public.questions set active = true where kind = 'write' and key <> 'prem_only';
delete from public.daily_sets where couple_id = :'cpl';
delete from public.questions where key = 'prem_only';

-- Answers -----------------------------------------------------------------------------------------------------------
delete from public.daily_sets where couple_id = :'cpl';
select tests.authenticate_as(:'a');
select public.get_today_set() as t \gset
select tests.clear_auth();
select :'t'::jsonb ->> 'set_id' as sid \gset
select (:'t'::jsonb -> 'items' -> 0 ->> 'question_id') as q1, (:'t'::jsonb -> 'items' -> 1 ->> 'question_id') as q2,
       (:'t'::jsonb -> 'items' -> 2 ->> 'question_id') as q3, (:'t'::jsonb -> 'items' -> 3 ->> 'question_id') as q4,
       (:'t'::jsonb -> 'items' -> 3 ->> 'item_id') as item4 \gset

select tests.authenticate_as(:'a');
select throws_ok(format($$select public.submit_answer(%L, %L, 9, null)$$, :'sid', :'q1'), 'P0001', 'FLOVE:INVALID:choice', 'choice outside the options is refused');
select throws_ok(format($$select public.submit_answer(%L, %L, 2, null)$$, :'sid', :'q3'), 'P0001', 'FLOVE:INVALID:choice', 'yes/no only has 0 and 1');
select throws_ok(format($$select public.submit_answer(%L, %L, null, 'x')$$, :'sid', :'q2'), 'P0001', 'FLOVE:INVALID:choice', 'choice questions refuse text');
select throws_ok(format($$select public.submit_answer(%L, %L, null, '   ')$$, :'sid', :'q4'), 'P0001', 'FLOVE:INVALID:text', 'write questions need text');
select throws_ok(format($$select public.submit_answer(%L, %L, 0, null)$$, :'sid', :'q4'), 'P0001', 'FLOVE:INVALID:text', 'write questions refuse a choice');
select throws_ok(format($$select public.submit_answer(%L, %L, null, %L)$$, :'sid', :'q4', repeat('x', 1001)), 'P0001', 'FLOVE:INVALID:text', 'text is limited to 1000 characters');
select throws_ok(format($$select public.submit_answer(%L, %L, 0, null)$$, gen_random_uuid(), :'q1'), 'P0001', 'FLOVE:NOT_FOUND', 'unknown sets are refused');
select throws_ok(format($$insert into public.answers (couple_id, set_id, question_id, user_id, choice) values (%L, %L, %L, %L, 0)$$, :'cpl', :'sid', :'q1', :'a'),
                 '42501', null, 'clients cannot insert answers directly');

select public.submit_answer(:'sid'::uuid, :'q1'::uuid, 1, null);
select public.submit_answer(:'sid'::uuid, :'q4'::uuid, null, 'SECRET-WORDS');
select is((select count(*)::int from public.answers), 2, 'I see my own answers');
select lives_ok(format($$select public.submit_answer(%L, %L, 2, null)$$, :'sid', :'q1'), 'I can change my answer before my partner answers');
select is((select choice from public.answers where question_id = :'q1'::uuid), 2, 'the change is saved');
select tests.clear_auth();

-- Reveal rule ------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.answers), 0, 'the partner answer stays hidden before I answer');
select is((select count(*)::int from public.thread_messages), 0, 'and so does the thread');
select throws_ok(format($$select public.post_thread_message('question', %L, 'peek')$$, :'item4'), 'P0001', 'FLOVE:NOT_FOUND', 'no posting before answering');
select throws_ok(format($$select public.mark_read('question', %L)$$, :'item4'), 'P0001', 'FLOVE:NOT_FOUND', 'no read marker before answering');
select public.submit_answer(:'sid'::uuid, :'q1'::uuid, 0, null);
select is((select count(*)::int from public.answers where question_id = :'q1'::uuid), 2, 'after answering that question I see both answers');
select is((select count(*)::int from public.answers where question_id = :'q4'::uuid), 0, 'other questions stay hidden');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select throws_ok(format($$select public.submit_answer(%L, %L, 1, null)$$, :'sid', :'q1'), 'P0001', 'FLOVE:ALREADY_ANSWERED', 'no change after the partner answered');
select tests.clear_auth();

-- Threads and reads -------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'b');
select public.submit_answer(:'sid'::uuid, :'q4'::uuid, null, 'partner words');
select public.post_thread_message('question', :'item4'::uuid, 'Hello there');
select public.mark_read('question', :'item4'::uuid);
select is((select count(*)::int from public.reads), 1, 'the read marker is stored');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select is((select count(*)::int from public.thread_messages), 1, 'I can read the thread because I answered that question too');
select is((select body from public.thread_messages), 'Hello there', 'with the message text');
select public.submit_answer(:'sid'::uuid, :'q2'::uuid, 0, null);
select public.submit_answer(:'sid'::uuid, :'q3'::uuid, 1, null);
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where type = 'questions_completed'), 0, 'not completed while the partner is missing answers');
select tests.authenticate_as(:'b');
select public.submit_answer(:'sid'::uuid, :'q2'::uuid, 0, null);
select public.submit_answer(:'sid'::uuid, :'q3'::uuid, 1, null);
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where type = 'questions_completed'), 1, 'questions_completed is emitted when both answered all four');

select tests.authenticate_as(:'c');
select is((select count(*)::int from public.answers) + (select count(*)::int from public.thread_messages), 0, 'strangers see nothing');
select throws_ok(format($$select public.post_thread_message('question', %L, 'hi')$$, :'item4'), 'P0001', null, 'strangers cannot post');
select tests.clear_auth();

-- A set older than yesterday is closed
update public.daily_sets set day = day - 5 where id = :'sid'::uuid;
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.submit_answer(%L, %L, 0, null)$$, :'sid', :'q1'), 'P0001', 'FLOVE:EXPIRED', 'sets older than yesterday are closed');
select tests.clear_auth();
select is((select count(*)::int from pg_publication_tables where pubname = 'supabase_realtime' and tablename = 'thread_messages'), 1, 'thread_messages is in the realtime publication');

-- Feed -------------------------------------------------------------------------------------------------------------
select is((select count(*)::int from public.feed_events where type = 'question_answered'), 8, 'every first answer emitted question_answered');
select is((select count(*)::int from public.feed_events where type = 'thread_message'), 1, 'and the thread message a thread_message event');
select is((select count(*)::int from public.feed_events where payload::text ilike '%SECRET-WORDS%' or payload::text ilike '%partner words%'
           or payload::text ilike '%Hello there%'), 0, 'no payload carries an answer or message text');

select * from finish();
rollback;

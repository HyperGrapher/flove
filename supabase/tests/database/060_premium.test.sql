-- M06: content catalog, tester premium switch, premium-only questions, question history.
begin;
select plan(36);

select tests.create_user('pa@example.test', 'Pia') as a \gset
select tests.create_user('pb@example.test', 'Pit') as b \gset
select tests.create_user('pc@example.test', 'Pol') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset

-- Content catalog ---------------------------------------------------------------------------------------------------
select is((select count(*)::int from public.question_categories), 12, 'twelve categories');
select cmp_ok((select count(*)::int from public.questions where active and not premium), '>=', 400, '400+ free questions');
select cmp_ok((select count(*)::int from public.questions where active and premium), '>=', 200, '200+ premium questions');
select is((select count(distinct category)::int from public.questions where not premium), 8, 'free questions in 8 packs');
select is((select count(distinct category)::int from public.questions where premium), 4, 'premium questions in 4 packs');
select is((select count(*)::int from public.questions q where active
           and not exists (select 1 from public.question_texts t where t.question_id = q.id and t.locale = 'de')), 0,
          'every active question has a German text');
select is((select count(*)::int from public.questions q join public.question_texts en on en.question_id = q.id and en.locale = 'en'
           join public.question_texts de on de.question_id = q.id and de.locale = 'de'
           where coalesce(array_length(en.options, 1), 0) <> coalesce(array_length(de.options, 1), 0)), 0,
          'English and German have the same number of options');
select is((select count(*)::int from public.question_texts where char_length(prompt) > 160), 0, 'no prompt is longer than 160 characters');
select is((select count(*)::int from (select kind, depth from public.questions where not premium and active
           group by kind, depth) x), 12, 'free questions cover every kind at every depth');

-- Tester switch -----------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.set_test_premium(true)$$, 'P0001', 'FLOVE:FORBIDDEN', 'a non-tester cannot switch premium on');
select tests.clear_auth();
select is((select premium_source from public.couples where id = :'cpl'), 'none', 'and nothing changed');

update public.profiles set is_tester = true where id in (:'a', :'c');
select tests.authenticate_as(:'c');
select throws_ok($$select public.set_test_premium(true)$$, 'P0001', 'FLOVE:NOT_PAIRED', 'an unpaired tester has no couple to switch');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select is((public.set_test_premium(true) ->> 'changed')::boolean, true, 'a tester switches premium on');
select is(public.is_premium(:'cpl'), true, 'the couple is premium');
select is((select premium_source from public.couples where id = :'cpl'), 'test', 'with source test');
select is((public.set_test_premium(true) ->> 'changed')::boolean, false, 'switching on twice changes nothing');
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'premium_changed'), 1,
          'one premium_changed event, not two');
select is((select payload ->> 'source' from public.feed_events where couple_id = :'cpl' and type = 'premium_changed'), 'test',
          'it carries the new source');

select tests.authenticate_as(:'b');
select is(public.is_premium(:'cpl'), true, 'the partner (not a tester) sees premium too');
select is((select premium_source from public.couples where id = :'cpl'), 'test', 'and reads the source through RLS');
select throws_ok($$update public.couples set premium_source = 'none'$$, '42501', null, 'the app cannot write the entitlement itself');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select is((public.set_test_premium(false) ->> 'source'), 'none', 'a tester switches premium off');
select is(public.is_premium(:'cpl'), false, 'the couple is free again');
select tests.clear_auth();

update public.couples set premium_source = 'play', premium_until = now() + interval '10 days' where id = :'cpl';
select tests.authenticate_as(:'a');
select is((public.set_test_premium(false) ->> 'source'), 'play', 'switching off never touches a Play subscription');
select is((public.set_test_premium(true) ->> 'changed')::boolean, false, 'nor does switching on');
select tests.clear_auth();
select is((select premium_source from public.couples where id = :'cpl'), 'play', 'the source is still play');
update public.couples set premium_source = 'none', premium_until = null where id = :'cpl';

select is((select has_function_privilege('anon', 'public.set_test_premium(boolean)', 'execute')), false, 'anon cannot call set_test_premium');

-- Premium questions only for premium couples ------------------------------------------------------------------------
delete from public.daily_sets where couple_id = :'cpl';
insert into public.daily_sets (couple_id, day) select :'cpl', current_date - 100 - g from generate_series(1, 30) g;
select private.fill_daily_set(:'cpl', s.id, false) from public.daily_sets s where s.couple_id = :'cpl';
select is((select count(*)::int from public.daily_set_items i join public.daily_sets s on s.id = i.set_id
           join public.questions q on q.id = i.question_id where s.couple_id = :'cpl' and q.premium), 0,
          'thirty free sets contain no premium question');
delete from public.daily_sets where couple_id = :'cpl';
insert into public.daily_sets (couple_id, day) select :'cpl', current_date - 100 - g from generate_series(1, 60) g;
select private.fill_daily_set(:'cpl', s.id, true) from public.daily_sets s where s.couple_id = :'cpl';
select cmp_ok((select count(*)::int from public.daily_set_items i join public.daily_sets s on s.id = i.set_id
               join public.questions q on q.id = i.question_id where s.couple_id = :'cpl' and q.premium), '>', 0,
              'premium sets mix premium questions in');
delete from public.daily_sets where couple_id = :'cpl';

-- Question history --------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.question_history()$$, 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'history needs premium');
select tests.clear_auth();

update public.couples set premium_source = 'test' where id = :'cpl';
insert into public.daily_sets (couple_id, day) values (:'cpl', current_date - 3), (:'cpl', current_date - 2), (:'cpl', current_date - 1);
select private.fill_daily_set(:'cpl', s.id, true) from public.daily_sets s where s.couple_id = :'cpl';
-- day -3: first two questions answered by both; day -2: one question answered by one partner only; day -1: nothing
insert into public.answers (couple_id, set_id, question_id, user_id, choice, text_value)
select :'cpl', s.id, i.question_id, u.uid,
       case when q.kind = 'write' then null when q.kind = 'yes_no' then 1 else 0 end,
       case when q.kind = 'write' then 'text ' || u.who else null end
from public.daily_sets s
join public.daily_set_items i on i.set_id = s.id and i.position <= 2
join public.questions q on q.id = i.question_id
cross join (values (:'a'::uuid, 'a'), (:'b'::uuid, 'b')) u(uid, who)
where s.couple_id = :'cpl' and s.day = current_date - 3;
insert into public.answers (couple_id, set_id, question_id, user_id, choice, text_value)
select :'cpl', s.id, i.question_id, :'a', case when q.kind = 'write' then null else 0 end,
       case when q.kind = 'write' then 'alone' else null end
from public.daily_sets s join public.daily_set_items i on i.set_id = s.id and i.position = 1
join public.questions q on q.id = i.question_id
where s.couple_id = :'cpl' and s.day = current_date - 2;

select tests.authenticate_as(:'a');
select public.question_history() as h \gset
select is(jsonb_array_length(:'h'::jsonb), 1, 'history lists only days where both answered something');
select is((:'h'::jsonb -> 0 ->> 'day')::date, current_date - 3, 'that is the day both answered');
select is(jsonb_array_length(:'h'::jsonb -> 0 -> 'items'), 2, 'with the two questions both answered');
select is((:'h'::jsonb -> 0 -> 'items' -> 0 -> 'theirs') <> '{}'::jsonb, true, 'and my partner''s answer');
select is(jsonb_array_length(public.question_history(current_date - 3)), 0, 'before_day pages backwards');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select throws_ok($$select public.question_history()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'unpaired users have no history');
select tests.clear_auth();

select * from finish();
rollback;

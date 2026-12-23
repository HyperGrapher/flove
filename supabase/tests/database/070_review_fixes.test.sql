-- Review 2026-12-17: time zone and language (H1, L5), answer lock (M1), daily set reads (M2, M3), ended couples (M4),
-- dev environment gate (M5).
begin;
select plan(42);

-- M17 (D-254): a new zone counts from the next day; this lets that moment come.
create function tests.next_day_rule(p_couple uuid) returns void language sql security definer as $$
  update public.couples set pending_from = now() where id = p_couple and pending_from is not null;
  select private.settle_day_rules(p_couple);
$$;
grant execute on function tests.next_day_rule(uuid) to authenticated;
select tests.create_user('ra@example.test', 'Ria') as a \gset
select tests.create_user('rb@example.test', 'Rob') as b \gset
select tests.create_user('rc@example.test', 'Ray') as c \gset
select tests.create_user('rd@example.test', 'Rex') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset

-- H1: locale and time zone ------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.set_my_locale_and_timezone('fr', 'Europe/Berlin')$$, 'P0001', 'FLOVE:INVALID:locale',
                 'H1: only en and de are accepted');
select throws_ok($$select public.set_my_locale_and_timezone('de', 'Mars/Olympus')$$, 'P0001', 'FLOVE:INVALID:timezone',
                 'H1: an unknown time zone is refused');
select throws_ok($$select public.set_my_locale_and_timezone('de', null)$$, 'P0001', 'FLOVE:INVALID:timezone',
                 'H1: a missing time zone is refused');
select lives_ok($$select public.set_my_locale_and_timezone('de', 'Europe/Berlin')$$, 'H1: a valid pair is stored');
select is((select locale || '/' || timezone from public.profiles where id = :'a'), 'de/Europe/Berlin',
          'H1: the profile has the phone''s language and zone');
select is((select timezone from public.couples where id = :'cpl'), 'Europe/Berlin',
          'H1: a couple still on UTC follows the first device');
select tests.clear_auth();

select tests.authenticate_as(:'b');
select public.set_my_locale_and_timezone('en', 'Europe/Istanbul');
select is((select timezone from public.couples where id = :'cpl'), 'Europe/Berlin',
          'H1: the second partner does not move the couple''s zone');
select is((select timezone from public.profiles where id = :'b'), 'Europe/Istanbul', 'H1: but their own profile is stored');
select lives_ok($$select public.set_couple_timezone('Europe/Istanbul')$$, 'H1: set_couple_timezone changes the couple');
select tests.next_day_rule(:'cpl');
select is((select timezone from public.couples where id = :'cpl'), 'Europe/Istanbul', 'H1: the couple zone changed');
select throws_ok($$select public.set_couple_timezone('Nowhere/Land')$$, 'P0001', 'FLOVE:INVALID:timezone',
                 'H1: set_couple_timezone validates the zone');
select throws_ok($$update public.profiles set timezone = 'Mars/Olympus' where id = auth.uid()$$, '42501', null,
                 'L5: timezone cannot be written directly');
select throws_ok($$update public.profiles set locale = 'de' where id = auth.uid()$$, '42501', null,
                 'L5: locale cannot be written directly');
select throws_ok($$update public.profiles set onboarding_step = 99 where id = auth.uid()$$, '42501', null,
                 'L5: onboarding_step cannot be written directly');
select lives_ok($$update public.profiles set display_name = 'Robert' where id = auth.uid()$$, 'L5: the name is still writable');
select tests.clear_auth();

select tests.authenticate_as(:'c');
select lives_ok($$select public.set_my_locale_and_timezone('de', 'Europe/Berlin')$$, 'H1: works without a couple');
select throws_ok($$select public.set_couple_timezone('Europe/Berlin')$$, 'P0001', 'FLOVE:NOT_PAIRED',
                 'H1: set_couple_timezone needs a couple');
select tests.clear_auth();
select tests.authenticate_anon();
select throws_ok($$select public.set_my_locale_and_timezone('de', 'Europe/Berlin')$$, '42501', null, 'H1: anon is refused');
select tests.clear_auth();

-- M2, M3: the daily set -----------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.get_today_set() ->> 'set_id' as s1 \gset
select is(public.get_today_set() ->> 'set_id', :'s1', 'M3: a second call returns the same set');
select tests.clear_auth();
select is((select count(*)::int from public.daily_set_items where set_id = :'s1'::uuid), 4, 'M2: a new set has four questions');
select is((select count(distinct q.kind)::int from public.daily_set_items i join public.questions q on q.id = i.question_id
           where i.set_id = :'s1'::uuid), 4, 'M2: one question per kind');
select is((select count(*)::int from public.daily_set_items i join public.questions q on q.id = i.question_id
           where i.set_id = :'s1'::uuid and q.premium), 0, 'M2: no premium question for a free couple');
select is((select count(*)::int from public.daily_sets where couple_id = :'cpl'), 1, 'M3: reading creates no second row');
select is((select count(*)::int from public.daily_set_items where set_id = :'s1'::uuid), 4, 'M3: nor extra items');

-- The next set (built for yesterday here) prefers questions the couple has not seen.
insert into public.daily_sets (couple_id, day) values (:'cpl', private.couple_day_at(:'cpl', now()) - 1) returning id as ys \gset
select private.fill_daily_set(:'cpl', :'ys'::uuid, false);
select is((select count(*)::int from public.daily_set_items where set_id = :'ys'::uuid), 4, 'M2: the second set also has four');
select is((select count(*)::int from (
             select question_id from public.daily_set_items where set_id = :'s1'::uuid
             intersect select question_id from public.daily_set_items where set_id = :'ys'::uuid) x), 0,
          'M2: unseen questions come first, so the sets do not overlap');

-- M1: submit_answer ----------------------------------------------------------------------------------------------------
select (select i.question_id from public.daily_set_items i where i.set_id = :'s1'::uuid and i.position = 1) as q1,
       (select i.question_id from public.daily_set_items i where i.set_id = :'s1'::uuid and i.position = 2) as q2,
       (select i.question_id from public.daily_set_items i where i.set_id = :'s1'::uuid and i.position = 3) as q3,
       (select i.question_id from public.daily_set_items i where i.set_id = :'s1'::uuid and i.position = 4) as q4,
       (select q.kind from public.daily_set_items i join public.questions q on q.id = i.question_id where i.set_id = :'s1'::uuid and i.position = 1) as k1,
       (select q.kind from public.daily_set_items i join public.questions q on q.id = i.question_id where i.set_id = :'s1'::uuid and i.position = 2) as k2,
       (select q.kind from public.daily_set_items i join public.questions q on q.id = i.question_id where i.set_id = :'s1'::uuid and i.position = 3) as k3,
       (select q.kind from public.daily_set_items i join public.questions q on q.id = i.question_id where i.set_id = :'s1'::uuid and i.position = 4) as k4 \gset
select tests.authenticate_as(:'a');
select is((public.submit_answer(:'s1'::uuid, :'q1'::uuid, 0, null) ->> 'changed')::boolean, false, 'M1: the first answer is new');
select is((public.submit_answer(:'s1'::uuid, :'q1'::uuid, 0, null) ->> 'changed')::boolean, true,
          'M1: a repeated call is a change, not a constraint error');
select is((select count(*)::int from public.answers where set_id = :'s1'::uuid and user_id = :'a'), 1, 'M1: still one answer');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'question_answered'), 1,
          'M1: the repeated call emitted nothing');
select tests.clear_auth();

-- Both partners answer all four questions; the last answer completes the set exactly once.
select tests.authenticate_as(:'a');
select public.submit_answer(:'s1'::uuid, :'q2'::uuid, case when :'k2' = 'write' then null else 0 end, case when :'k2' = 'write' then 'because' end);
select public.submit_answer(:'s1'::uuid, :'q3'::uuid, case when :'k3' = 'write' then null else 0 end, case when :'k3' = 'write' then 'because' end);
select public.submit_answer(:'s1'::uuid, :'q4'::uuid, case when :'k4' = 'write' then null else 0 end, case when :'k4' = 'write' then 'because' end);
select tests.clear_auth();
select tests.authenticate_as(:'b');
select public.submit_answer(:'s1'::uuid, :'q1'::uuid, case when :'k1' = 'write' then null else 0 end, case when :'k1' = 'write' then 'because' end);
select public.submit_answer(:'s1'::uuid, :'q2'::uuid, case when :'k2' = 'write' then null else 0 end, case when :'k2' = 'write' then 'because' end);
select public.submit_answer(:'s1'::uuid, :'q3'::uuid, case when :'k3' = 'write' then null else 0 end, case when :'k3' = 'write' then 'because' end);
select public.submit_answer(:'s1'::uuid, :'q4'::uuid, case when :'k4' = 'write' then null else 0 end, case when :'k4' = 'write' then 'because' end);
select tests.clear_auth();
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'questions_completed'), 1,
          'M1: questions_completed is emitted once, when the last answer arrives');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.submit_answer(%L, %L, 1, null)$$, :'s1', :'q1'), 'P0001', 'FLOVE:ALREADY_ANSWERED',
                 'M1: an answer is locked once the partner answered too');
select tests.clear_auth();

-- M4: an ended couple stays visible to its ex-members for a while --------------------------------------------------
select tests.make_couple(:'c', :'d') as cpl2 \gset
select tests.authenticate_as(:'c');
select public.unpair();
select is((select count(*)::int from public.couples where id = :'cpl2'), 1, 'M4: the ex-member can still read the ended couple row');
select is((select status from public.couples where id = :'cpl2'), 'ended', 'M4: and it says ended');
select is(private.my_couple_id(), null, 'M4: but there is no active couple');
select tests.clear_auth();
select tests.authenticate_as(:'d');
select is((select status from public.couples where id = :'cpl2'), 'ended', 'M4: the partner can read it too (Realtime delivers the update)');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.couples where id = :'cpl2'), 0, 'M4: other couples cannot read it');
select tests.clear_auth();
update public.couple_members set left_at = now() - interval '8 days' where couple_id = :'cpl2';
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.couples where id = :'cpl2'), 0, 'M4: after a week the ended couple is gone from view');
select tests.clear_auth();

-- M5: the dev environment gate -----------------------------------------------------------------------------------------
update public.profiles set is_tester = true where id = :'a';
select tests.authenticate_as(:'a');
select lives_ok($$select public.dev_partner_status()$$, 'M5: a tester works in a dev environment');
select tests.clear_auth();
delete from private.settings where key = 'environment';
select tests.authenticate_as(:'a');
select throws_ok($$select public.dev_partner_status()$$, 'P0001', 'FLOVE:FORBIDDEN', 'M5: no environment row, no tester functions');
select throws_ok($$select public.set_test_premium(true)$$, 'P0001', 'FLOVE:FORBIDDEN', 'M5: and no test premium');
select tests.clear_auth();
select tests.authenticate_as(:'a');
select throws_ok($$select * from private.settings$$, '42501', null, 'M5: settings are not readable through the API');
select tests.clear_auth();

select * from finish();
rollback;

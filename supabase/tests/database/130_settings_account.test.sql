-- M17: couple settings, the changing day start, the unpair push, the export and account deletion.
begin;
select plan(70);

select tests.create_user('s-a@example.test', 'Ada') as a \gset
select tests.create_user('s-b@example.test', 'Ben') as b \gset
select tests.create_user('s-c@example.test', 'Cem') as c \gset
select tests.make_couple(:'a', :'b', 'UTC') as cpl \gset

-- The day rule, at fixed moments --------------------------------------------------------------------------------------
create function tests.rule(p_couple uuid, p_start int, p_pending int, p_from timestamptz, p_day date) returns void language sql security definer as $$
  update public.couples set day_start = p_start, pending_day_start = p_pending, pending_from = p_from, pending_day = p_day where id = p_couple
$$;
create function tests.day(p_couple uuid, p_at timestamptz) returns text language sql security definer as $$
  select private.couple_day_at(p_couple, p_at)::text $$;
create function tests.next(p_couple uuid, p_at timestamptz) returns timestamptz language sql security definer as $$
  select private.couple_next_day_start_at(p_couple, p_at) $$;
create function tests.couple(p_couple uuid) returns public.couples language sql security definer as $$
  select * from public.couples where id = p_couple $$;
create function tests.settle() returns void language sql security definer as $$ select private.settle_day_rules() $$;
create function tests.outbox(p_user uuid, p_kind text) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.tick() returns void language sql security definer as $$ select private.daily_new_day_tick() $$;

-- 00:00 becomes 06:00, changed on Monday afternoon: Monday lasts until Tuesday 06:00
select tests.rule(:'cpl', 0, 360, '2026-03-03 06:00Z', '2026-03-02');
select is(tests.day(:'cpl', '2026-03-02 15:00Z'), '2026-03-02', 'later start: the running day stays');
select is(tests.next(:'cpl', '2026-03-02 15:00Z'), '2026-03-03 06:00Z'::timestamptz, 'later start: the next day begins by the new rule');
select is(tests.day(:'cpl', '2026-03-03 03:00Z'), '2026-03-02', 'later start: the night still belongs to the old day');
select is(tests.next(:'cpl', '2026-03-03 03:00Z'), '2026-03-03 06:00Z'::timestamptz, 'later start: also after the old boundary');
select is(tests.day(:'cpl', '2026-03-03 06:00Z'), '2026-03-03', 'later start: then the next day, none skipped');
select is(tests.next(:'cpl', '2026-03-03 07:00Z'), '2026-03-04 06:00Z'::timestamptz, 'later start: and so on');
select is(tests.day(:'cpl', '2026-03-01 23:00Z'), '2026-03-01', 'earlier moments keep the old rule');
select is(tests.next(:'cpl', '2026-03-01 23:00Z'), '2026-03-02 00:00Z'::timestamptz, 'and their boundary');
-- 06:00 becomes 00:00, changed at Monday 03:00 (still Sunday): Sunday ends at 06:00, Tuesday starts at midnight
select tests.rule(:'cpl', 360, 0, '2026-03-02 06:00Z', '2026-03-01');
select is(tests.day(:'cpl', '2026-03-02 03:00Z'), '2026-03-01', 'earlier start: the running day is not cut short');
select is(tests.day(:'cpl', '2026-03-02 06:00Z'), '2026-03-02', 'earlier start: then Monday');
select is(tests.next(:'cpl', '2026-03-02 06:00Z'), '2026-03-03 00:00Z'::timestamptz, 'earlier start: which ends by the new rule');

-- For every pair of start times, changed right now: the day never moves at once, and the next one follows directly
create function tests.sweep(p_couple uuid) returns int language plpgsql security definer as $$
declare o int; n int; v_before date; v_row public.couples; v_next timestamptz; v_bad int := 0;
begin
  for o in 0 .. 23 loop
    for n in 0 .. 23 loop
      update public.couples set day_start = o * 60, pending_day_start = null, pending_from = null, pending_day = null where id = p_couple;
      v_before := private.couple_day_at(p_couple, now());
      perform private.plan_day_rule(p_couple, n * 60, 'UTC');
      v_next := private.couple_next_day_start_at(p_couple, now());
      select * into v_row from public.couples where id = p_couple;
      if private.couple_day_at(p_couple, now()) <> v_before or v_next <= now() or v_next > now() + interval '48 hours'
         or private.couple_day_at(p_couple, v_next - interval '1 second') <> v_before
         or private.couple_day_at(p_couple, v_next) <> v_before + 1
         or (o <> n and v_row.pending_day_start is distinct from n * 60) or (o = n and v_row.pending_from is not null) then
        v_bad := v_bad + 1;
      end if;
    end loop;
  end loop;
  return v_bad;
end $$;
select is(tests.sweep(:'cpl'), 0, 'all 576 changes of the start hour keep today and lead straight to tomorrow');

-- update_couple_settings ----------------------------------------------------------------------------------------------
select tests.rule(:'cpl', 0, null, null, null);
grant execute on all functions in schema tests to authenticated;
select tests.authenticate_as(:'c');
select throws_ok($$select public.update_couple_settings(p_day_start => 60)$$, 'P0001', 'FLOVE:NOT_PAIRED', 'nobody without a couple changes settings');
select tests.authenticate_as(:'a');
select throws_ok($$select public.update_couple_settings(p_day_start => 1440)$$, 'P0001', 'FLOVE:INVALID:day_start', 'a start outside the day is refused');
select throws_ok($$select public.update_couple_settings(p_timezone => 'Mars/Base')$$, 'P0001', 'FLOVE:INVALID:timezone', 'an unknown zone is refused');
select throws_ok($$select public.update_couple_settings(p_together_since => current_date + 3)$$, 'P0001', 'FLOVE:INVALID:day', 'a start date in the future is refused');
select public.couple_today(:'cpl') as today \gset
select is((public.update_couple_settings(p_day_start => 360) #>> '{couple,pending_day_start}')::int, 360, 'the new start waits');
select is((tests.couple(:'cpl')).day_start, 0, 'while the old one still counts');
select is(public.couple_today(:'cpl'), :'today'::date, 'and today stays today');
select tests.authenticate_as(:'b');
select is((public.get_my_couple() #>> '{couple,pending_day_start}')::int, 360, 'the partner sees what is coming');
select is((select payload ->> 'minutes' from public.feed_events where couple_id = :'cpl' and type = 'couple_settings_changed'), '360', 'and reads it in the feed');
select is(tests.outbox(:'b', 'couple_settings_changed'), 0, 'without a push');
select public.update_couple_settings(p_day_start => 360);
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'couple_settings_changed'), 1, 'saving the same again says nothing');
select public.update_couple_settings(p_day_start => 0);
select is((tests.couple(:'cpl')).pending_from, null, 'taking it back leaves nothing waiting');
select public.update_couple_settings(p_together_since => '2024-10-30');
select is((tests.couple(:'cpl')).together_since, '2024-10-30'::date, 'either of us can set the start date');
select is((select payload ->> 'day' from public.feed_events where couple_id = :'cpl' and payload ->> 'what' = 'together_since'), '2024-10-30', 'with its own feed row');
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto and kind = 'anniversary'), 1, 'and the anniversary follows');
select public.set_couple_timezone('Europe/Istanbul');
select is((tests.couple(:'cpl')).pending_timezone, 'Europe/Istanbul', 'a new time zone waits for tomorrow too');

-- settling, and the new-day job
reset role;
update public.couples set day_start = 0, timezone = 'UTC', pending_timezone = null, pending_day_start = 720, pending_from = now() - interval '5 minutes',
  pending_day = private.day_at(now(), 0, 'UTC') - 1 where id = :'cpl';
select tests.tick();
select is((tests.couple(:'cpl')).day_start, 720, 'the job makes a change that is due permanent');
select is((tests.couple(:'cpl')).pending_from, null, 'and clears it');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'new_day'), 1, 'a day that began with the change still announces its questions');
select tests.tick();
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'new_day'), 1, 'once');
select tests.rule(:'cpl', 0, null, null, null);

-- Profile and hidden events -------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
update public.profiles set display_name = 'Ada L.' where id = :'a';
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'profile_changed' and silent), 1, 'a new name reaches the partner silently');
select id as anniv from public.events where couple_id = :'cpl' and auto and kind = 'anniversary' \gset
select is(public.hidden_events(), '[]'::jsonb, 'nothing is hidden');
select public.set_event_hidden(:'anniv', true);
select is(public.hidden_events() #>> '{0,id}', :'anniv', 'a hidden anniversary is listed');
select is(public.hidden_events() #>> '{0,day}', '2024-10-30', 'with its day');
select tests.authenticate_as(:'c');
select throws_ok($$select public.hidden_events()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'not for somebody else');
select tests.authenticate_as(:'b');
select public.set_event_hidden(:'anniv', false);
select is(public.hidden_events(), '[]'::jsonb, 'either of us brings it back');

-- Export --------------------------------------------------------------------------------------------------------------
reset role;
insert into public.questions (id, key, category, depth, kind, premium, active)
  select '00000000-0000-4000-8000-0000000000e1', 'export_q1', category, depth, 'write', false, false from public.questions limit 1;
insert into public.questions (id, key, category, depth, kind, premium, active)
  select '00000000-0000-4000-8000-0000000000e2', 'export_q2', category, depth, 'yes_no', false, false from public.questions limit 1;
insert into public.question_texts (question_id, locale, prompt) values
  ('00000000-0000-4000-8000-0000000000e1', 'en', 'First question?'), ('00000000-0000-4000-8000-0000000000e2', 'en', 'Second question?');
insert into public.daily_sets (id, couple_id, day) values ('00000000-0000-4000-8000-0000000000d1', :'cpl', '2026-01-05');
insert into public.answers (couple_id, set_id, question_id, user_id, text_value) values
  (:'cpl', '00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000e1', :'a', 'mine open'),
  (:'cpl', '00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000e1', :'b', 'theirs open');
insert into public.answers (couple_id, set_id, question_id, user_id, choice) values
  (:'cpl', '00000000-0000-4000-8000-0000000000d1', '00000000-0000-4000-8000-0000000000e2', :'b', 1);
insert into public.day_ratings (couple_id, user_id, day, rating, line) values (:'cpl', :'b', '2026-01-05', 4, 'SECRET rating');
insert into public.appreciations (couple_id, from_user, to_user, body, day) values (:'cpl', :'b', :'a', 'thanks for tea', '2026-01-05');
insert into public.memories (id, couple_id, created_by, title, happened_on) values ('00000000-0000-4000-8000-0000000000a1', :'cpl', :'a', 'Kas', '2025-07-01');
insert into public.memory_sides (memory_id, couple_id, user_id, body) values ('00000000-0000-4000-8000-0000000000a1', :'cpl', :'b', 'the sea');
insert into public.memory_photos (memory_id, couple_id, path, width, height, position)
  values ('00000000-0000-4000-8000-0000000000a1', :'cpl', :'cpl' || '/memories/00000000-0000-4000-8000-0000000000a1/x.webp', 10, 10, 0);
insert into public.letters (id, couple_id, from_user, to_user, title, occasion, trigger_kind, status) values
  ('00000000-0000-4000-8000-0000000000b1', :'cpl', :'b', :'a', 'Later', 'miss_me', 'anytime', 'delivered'),
  ('00000000-0000-4000-8000-0000000000b2', :'cpl', :'a', :'b', 'Mine', 'miss_me', 'anytime', 'draft');
insert into public.letter_bodies (letter_id, body) values
  ('00000000-0000-4000-8000-0000000000b1', 'SECRET letter'), ('00000000-0000-4000-8000-0000000000b2', 'my draft');

select tests.authenticate_as(:'a');
select public.export_my_data() as doc \gset
select is(:'doc'::jsonb #>> '{profile,name}', 'Ada L.', 'export: my profile');
select is(:'doc'::jsonb #>> '{couple,partner}', 'Ben', 'export: who I am with');
select is(jsonb_array_length(:'doc'::jsonb -> 'answers'), 2, 'export: both answers to a revealed question, none to an unrevealed one');
select is(:'doc'::jsonb #>> '{answers,0,question}', 'First question?', 'export: with the words of the question');
select ok(:'doc' not like '%SECRET%', 'export: no rating I have not earned and no letter I have not opened');
select ok(:'doc' like '%my draft%', 'export: my own draft is mine');
select is(:'doc'::jsonb #>> '{memories,0,sides,0,by}', 'partner', 'export: memories with both sides');
select is(:'doc'::jsonb #>> '{memories,0,photos,0,bucket}', 'couple-media', 'export: photos wait for a link');
select ok(:'doc' not like '%' || :'b' || '%', 'export: no account ids of the partner');
select tests.authenticate_as(:'b');
select is(public.export_my_data() #>> '{answers,0,answer}' is not null and public.export_my_data()::text like '%"answer": "no"%', true, 'export: yes or no in words');
select tests.authenticate_as(:'c');
select is(public.export_my_data() -> 'couple', 'null'::jsonb, 'export: works without a partner');
select is(public.export_my_data() -> 'memories', '[]'::jsonb, 'export: and holds nothing of others');

-- Only the service role gets near other people's files
select throws_ok(format('select * from public.account_files(%L)', :'a'), '42501', null, 'account_files is not for the app');
select throws_ok('select * from public.purge_orphans()', '42501', null, 'nor is purge_orphans');

-- Files
reset role;
insert into storage.objects (bucket_id, name, owner_id) values
  ('avatars', :'a' || '/p.webp', :'a'), ('avatars', :'b' || '/p.webp', :'b'), ('exports', :'a' || '/1.json', null),
  ('couple-media', :'cpl' || '/memories/a.webp', :'a'), ('couple-media', :'cpl' || '/memories/b.webp', :'b');
select is((select count(*)::int from public.account_files(:'a')), 3, 'my files: photo, export, what I uploaded');
select is((select count(*)::int from public.purge_orphans() where path like '%' || :'cpl' || '%' or path like :'a' || '%'), 0, 'nothing of a living couple is an orphan');
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where bucket_id = 'exports'), 0, 'my partner cannot see my export');
select tests.authenticate_as(:'a');
select is((select count(*)::int from storage.objects where bucket_id = 'exports'), 0, 'nor can I, without the link');

-- Unpair and deletion -------------------------------------------------------------------------------------------------
select public.unpair();
select is(tests.outbox(:'b', 'unpaired'), 1, 'unpair: the partner gets one push');
select is(tests.outbox(:'a', 'unpaired'), 0, 'unpair: not the one who did it');
select is((select count(*)::int from public.memories), 0, 'unpair: nothing of the couple is readable any more');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.memories) + (select count(*)::int from public.answers) + (select count(*)::int from public.feed_events), 0, 'unpair: for the partner neither');
select throws_ok('select public.unpair()', 'P0001', 'FLOVE:NOT_PAIRED', 'unpair: only once');
reset role;
select lives_ok(format('delete from auth.users where id = %L', :'a'), 'delete: the account goes with everything it wrote');
select is((select count(*)::int from public.answers where couple_id = :'cpl') || ' ' || (select count(*)::int from public.memories where couple_id = :'cpl'), '2 0', 'delete: what the partner wrote waits for them');
select is((select count(*)::int from public.purge_orphans() where path = :'a' || '/p.webp'), 1, 'purge: files of a deleted account are orphans');
delete from auth.users where id = :'b';
select is((select count(*)::int from public.purge_orphans() where path like :'cpl' || '%'), 2, 'purge: when both are gone, so is the folder');
select is((select count(*)::int from public.couples where id = :'cpl'), 0, 'purge: and the couple');

-- The Test partner unpairs --------------------------------------------------------------------------------------------
insert into private.settings (key, value) values ('environment', 'dev') on conflict (key) do update set value = 'dev';
update public.profiles set is_tester = true where id = :'c';
select tests.authenticate_as(:'c');
select public.create_invite();
select public.dev_create_partner();
select is(public.dev_partner_status() -> 'pending' ? 'unpair', false, 'bot: unpairing is never pending');
select is(public.dev_partner_act('unpair', '{}') ->> 'result', 'ok', 'bot: it unpairs when asked');
select is(public.get_my_couple(), null, 'bot: and I am on my own');
select is(tests.outbox(:'c', 'unpaired'), 1, 'bot: with the push');
select * from finish();
rollback;

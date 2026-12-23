-- Review M17 2026-12-23: day start before noon (H1), the unpair push in quiet hours (M2), the export of my own data and
-- of earlier couples (M1, M3).
begin;
select plan(31);

select tests.create_user('r-a@example.test', 'Ada') as a \gset
select tests.create_user('r-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b', 'UTC') as cpl \gset

create function tests.couple(p_couple uuid) returns public.couples language sql security definer as $$
  select * from public.couples where id = p_couple $$;
create function tests.outbox_flags(p_user uuid) returns text language sql security definer as $$
  select silent::text || ' ' || quiet::text from public.notification_outbox where user_id = p_user and kind = 'unpaired'
  order by created_at desc limit 1 $$;
grant execute on all functions in schema tests to authenticated;

-- H1 ----------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.update_couple_settings(p_day_start => 720)$$, 'P0001', 'FLOVE:INVALID:day_start', 'H1: noon is refused');
select throws_ok($$select public.update_couple_settings(p_day_start => 1320)$$, 'P0001', 'FLOVE:INVALID:day_start', 'H1: 22:00 is refused');
select lives_ok($$select public.update_couple_settings(p_day_start => 719)$$, 'H1: 11:59 is taken');

reset role;
update public.couples set day_start = 1320, pending_day_start = null, pending_from = null, pending_day = null where id = :'cpl';
select public.couple_today(:'cpl') as before \gset
select count(*) as rows_before from public.feed_events where couple_id = :'cpl' \gset
select private.reset_late_day_starts();
select is((tests.couple(:'cpl')).pending_day_start, 240, 'H1: a couple at 22:00 gets a waiting change to 04:00');
select ok((tests.couple(:'cpl')).pending_from > now(), 'H1: that waits for the next day');
select is((tests.couple(:'cpl')).day_start, 1320, 'H1: the running day keeps its rule');
select is(private.couple_day_at(:'cpl', now()), :'before'::date, 'H1: today stays today');
select is((select count(*) from public.feed_events where couple_id = :'cpl'), :'rows_before'::bigint, 'H1: without a feed row');
update public.couples set day_start = 360, pending_day_start = null, pending_from = null, pending_day = null where id = :'cpl';
select private.reset_late_day_starts();
select is((tests.couple(:'cpl')).pending_from, null, 'H1: a morning start is left alone');
update public.couples set day_start = 0 where id = :'cpl';

-- Something of mine and of my partner --------------------------------------------------------------------------------
insert into public.questions (id, key, category, depth, kind, premium, active)
  select '00000000-0000-4000-8000-0000000001e1', 'review_q1', category, depth, 'write', false, false from public.questions limit 1;
insert into public.question_texts (question_id, locale, prompt) values ('00000000-0000-4000-8000-0000000001e1', 'en', 'A question?');
insert into public.daily_sets (id, couple_id, day) values ('00000000-0000-4000-8000-0000000001d1', :'cpl', '2026-01-05');
insert into public.answers (couple_id, set_id, question_id, user_id, text_value) values
  (:'cpl', '00000000-0000-4000-8000-0000000001d1', '00000000-0000-4000-8000-0000000001e1', :'a', 'ada answered'),
  (:'cpl', '00000000-0000-4000-8000-0000000001d1', '00000000-0000-4000-8000-0000000001e1', :'b', 'ben answered');
insert into public.memories (id, couple_id, created_by, title, happened_on) values
  ('00000000-0000-4000-8000-0000000001a1', :'cpl', :'a', 'Ada memory', '2025-07-01'),
  ('00000000-0000-4000-8000-0000000001a2', :'cpl', :'b', 'Ben memory', '2025-07-02');
insert into public.memory_sides (memory_id, couple_id, user_id, body) values
  ('00000000-0000-4000-8000-0000000001a1', :'cpl', :'b', 'ben side of ada'),
  ('00000000-0000-4000-8000-0000000001a2', :'cpl', :'a', 'ada side of ben');
insert into storage.objects (bucket_id, name, owner_id) values
  ('couple-media', :'cpl' || '/memories/ada.webp', :'a'), ('couple-media', :'cpl' || '/memories/ben.webp', :'b');
insert into public.memory_photos (memory_id, couple_id, path, width, height, position) values
  ('00000000-0000-4000-8000-0000000001a1', :'cpl', :'cpl' || '/memories/ada.webp', 10, 10, 0),
  ('00000000-0000-4000-8000-0000000001a1', :'cpl', :'cpl' || '/memories/ben.webp', 10, 10, 1);
insert into public.letters (id, couple_id, from_user, to_user, title, occasion, trigger_kind, status) values
  ('00000000-0000-4000-8000-0000000001b1', :'cpl', :'a', :'b', 'From Ada', 'miss_me', 'anytime', 'opened'),
  ('00000000-0000-4000-8000-0000000001b2', :'cpl', :'b', :'a', 'From Ben', 'miss_me', 'anytime', 'opened');
insert into public.letter_bodies (letter_id, body) values
  ('00000000-0000-4000-8000-0000000001b1', 'ada letter'), ('00000000-0000-4000-8000-0000000001b2', 'ben letter');
insert into public.nudges (couple_id, from_user, day) values (:'cpl', :'a', '2026-01-05');
insert into public.game_prefs (user_id, comfort) values (:'a', 3) on conflict (user_id) do update set comfort = 3;
insert into public.game_rounds (id, couple_id, deck_id, type_key, mode, depth_cap, size)
  select '00000000-0000-4000-8000-0000000001c1', :'cpl', d.id, d.type_key, 'async', 1, 1 from public.game_decks d limit 1;
insert into public.game_growth (round_id, user_id, focus_area, wish) values
  ('00000000-0000-4000-8000-0000000001c1', :'a', 'time', 'ada wishes'),
  ('00000000-0000-4000-8000-0000000001c1', :'b', 'time', 'ben wishes');

-- M3 ----------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.export_my_data() as doc \gset
select is(:'doc'::jsonb #>> '{my_wishes,0,wish}', 'ada wishes', 'M3: my wish is in my export');
select is(jsonb_array_length(:'doc'::jsonb -> 'my_nudges'), 1, 'M3: the nudge I sent');
select is((:'doc'::jsonb #>> '{my_game_settings,comfort_level}')::int, 3, 'M3: my comfort level');
select is(:'doc'::jsonb -> 'earlier_couples', '[]'::jsonb, 'M1: nothing earlier while this is my first couple');
select tests.authenticate_as(:'b');
select ok(public.export_my_data()::text not like '%ada wishes%', 'M3: my wish is not in my partner''s export');

-- L11: the stamp that keeps an old export from being answered again
select tests.authenticate_as(:'a');
select public.membership_stamp() as paired \gset
select ok(:paired > 0, 'L11: a stamp while paired');

-- M2 and M1 ---------------------------------------------------------------------------------------------------------
reset role;
insert into public.notification_prefs (user_id, quiet_start, quiet_end)
  select :'b', m, (m + 60) % 1440
  from (select (extract(hour from now() at time zone p.timezone)::int * 60
                + extract(minute from now() at time zone p.timezone)::int) as m
        from public.profiles p where p.id = :'b') x
  on conflict (user_id) do update set quiet_start = excluded.quiet_start, quiet_end = excluded.quiet_end;
select tests.authenticate_as(:'a');
select public.unpair();
select is(tests.outbox_flags(:'b'), 'false true', 'M2: in quiet hours the push is quiet, not silent');
-- in one transaction now() stands still, so the pairing above is moved into the past for the comparison
reset role;
update public.couple_members set joined_at = joined_at - interval '1 minute' where couple_id = :'cpl';
update public.couple_members set left_at = now() + interval '1 second' where couple_id = :'cpl';
select tests.authenticate_as(:'a');
select ok(public.membership_stamp() > :paired, 'L11: unpairing changes it');
select tests.authenticate_as(:'b');
select ok(public.membership_stamp() > :paired, 'L11: for both');
select tests.authenticate_as(:'a');

select public.export_my_data() as doc \gset
select is(:'doc'::jsonb #>> '{earlier_couples,0,answers,0,answer}', 'ada answered', 'M1: my answer of the ended couple');
select is(:'doc'::jsonb #>> '{earlier_couples,0,answers,0,question}', 'A question?', 'M1: with the question');
select is(:'doc'::jsonb #>> '{earlier_couples,0,letters,0,text}', 'ada letter', 'M1: my letter');
select is(:'doc'::jsonb #>> '{earlier_couples,0,my_sides_on_partner_memories,0,text}', 'ada side of ben', 'M1: my side of their memory');
select is(jsonb_array_length(:'doc'::jsonb #> '{earlier_couples,0,memories,0,photos}'), 1, 'M1: only the photo I uploaded');
select is(:'doc'::jsonb #>> '{earlier_couples,0,my_wishes,0,wish}', 'ada wishes', 'M1: my wish');
select ok(:'doc' not like '%ben answered%' and :'doc' not like '%ben letter%' and :'doc' not like '%ben side%'
  and :'doc' not like '%ben wishes%' and :'doc' not like '%ben.webp%', 'M1: nothing the former partner wrote');
select tests.authenticate_as(:'b');
select public.export_my_data() as doc \gset
select is(:'doc'::jsonb #>> '{earlier_couples,0,answers,0,answer}', 'ben answered', 'M1: the other way round, their answer');
select ok(:'doc' not like '%ada answered%' and :'doc' not like '%ada letter%' and :'doc' not like '%ada side%'
  and :'doc' not like '%ada wishes%' and :'doc' not like '%ada.webp%', 'M1: and nothing of mine');

-- outside quiet hours
reset role;
delete from public.notification_prefs where user_id = :'b';
select tests.create_user('r-c@example.test', 'Cem') as c \gset
select tests.create_user('r-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'c', :'d', 'UTC') as cpl2 \gset
select tests.authenticate_as(:'c');
select public.unpair();
select is(tests.outbox_flags(:'d'), 'false false', 'M2: outside quiet hours neither quiet nor silent');

reset role;
select ok(not has_function_privilege('anon', 'private.export_earlier(text)', 'execute'), 'M1: not for anonymous callers');
select ok(not has_function_privilege('anon', 'public.membership_stamp()', 'execute'), 'L11: not for anonymous callers');
select ok(not has_function_privilege('authenticated', 'private.reset_late_day_starts()', 'execute'), 'H1: the reset is not for the app');
select * from finish();
rollback;

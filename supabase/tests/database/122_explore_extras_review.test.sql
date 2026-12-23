-- M16 review of 2026-12-23: the late check-in (H1), fixed questions (M1), cups per couple (M3), and L2 to L4.
begin;
select plan(39);

select tests.create_user('y-a@example.test', 'Ada') as a \gset
select tests.create_user('y-b@example.test', 'Ben') as b \gset
select tests.create_user('y-c@example.test', 'Cem') as c \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset

create function tests.say_all(p_checkin jsonb, p_n int) returns jsonb language sql as $$
  select jsonb_object_agg(k #>> '{question,key}', case k #>> '{question,kind}' when 'hearts' then jsonb_build_object('n', p_n)
    when 'experiment' then jsonb_build_object('tried', 'yes') else jsonb_build_object('text', 'words') end)
  from jsonb_array_elements(p_checkin -> 'cards') k
$$;
-- The week turns over: this check-in becomes last week's.
create function tests.week_later(p_checkin uuid) returns void language sql security definer as $$
  update public.checkins set monday = monday - 7, week = to_char(monday - 7, 'IYYY"-W"IW') where id = p_checkin
$$;
create function tests.finished_ago(p_checkin uuid, p_ago interval) returns void language sql security definer as $$
  update public.checkin_players set done_at = now() - p_ago where checkin_id = p_checkin
$$;
create function tests.experiment(p_couple uuid, p_user uuid, p_from int) returns uuid language sql security definer as $$
  insert into public.game_experiments (couple_id, round_id, area, title, from_user_id, starts_on, ends_on)
  select p_couple, r.id, 'fun', 'had one evening with no plans', p_user, private.couple_day_at(p_couple, now()) + p_from,
    private.couple_day_at(p_couple, now()) + p_from + 6
  from public.game_rounds r where r.couple_id = p_couple and r.type_key = 'grow_together' limit 1 returning id
$$;
grant execute on all functions in schema tests to authenticated;
select private.seed_game_deck('y-check', 'grow_together', false, 95, 'checkup', null, '{}', true, 'Y', 'd', 'h');
insert into public.game_rounds (couple_id, deck_id, type_key, mode, status, depth_cap, size, started_by)
  select :'cpl', id, 'grow_together', 'async', 'complete', 2, 8, :'a' from public.game_decks where key = 'y-check';

-- M1: the questions stay as they were when it was made -----------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.start_or_get_checkin() ->> 'id' as cid \gset
select tests.experiment(:'cpl', :'a', 0) as exp \gset
select tests.authenticate_as(:'b');
select is(jsonb_array_length(public.start_or_get_checkin() -> 'cards'), 6, 'M1: an experiment that starts later adds no question');
select is(public.start_or_get_checkin() -> 'experiment', 'null'::jsonb, 'M1: nor does the check-in name it');
select tests.authenticate_as(:'a');
select lives_ok(format($$select public.answer_checkin(%L, '{"connected": {"n": 4}, "heard": {"n": 4}, "fun": {"n": 4}}', true)$$, :'cid'), 'M1: so what I answered can be finished');

-- H1: the week turns over ----------------------------------------------------------------------------------------------
select is(public.get_checkin(:'cid') -> 'late_until', 'null'::jsonb, 'H1: nothing is late while the week runs');
select is(public.extras_state() -> 'late_checkin', 'null'::jsonb, 'H1: nor in the state');
select tests.week_later(:'cid');
select tests.finished_ago(:'cid', '1 day');
select is(public.extras_state() #>> '{late_checkin,id}', :'cid', 'H1: who finished still sees it wait');
select is(public.extras_state() -> 'checkin', 'null'::jsonb, 'H1: next to the new week');
select tests.authenticate_as(:'b');
select is(public.extras_state() #>> '{late_checkin,id}', :'cid', 'H1: who did not finish can still find it');
select is((public.extras_state() #>> '{late_checkin,late_until}')::timestamptz, now() + interval '2 days', 'H1: and until when');
select is((select count(*)::int from jsonb_array_elements(public.extras_state() #> '{late_checkin,cards}') k where k ->> 'theirs' is not null), 0, 'H1: without what the other said');
select tests.finished_ago(:'cid', '3 days');
select is(public.extras_state() -> 'late_checkin', 'null'::jsonb, 'H1: after three days it is gone');
select throws_ok(format($$select public.answer_checkin(%L, '{}')$$, :'cid'), 'P0001', 'FLOVE:EXPIRED', 'H1: and closed, by the same rule');
select tests.finished_ago(:'cid', '71 hours');
select is((public.answer_checkin(:'cid', tests.say_all(public.get_checkin(:'cid'), 5), true) ->> 'open')::boolean, true, 'H1: just in time it opens');
select is((public.extras_state() -> 'late_checkin', public.extras_state() #>> '{last_checkin,id}')::text, format('(null,%s)', :'cid'), 'H1: from then on it is the last one');

-- L2: One more week ----------------------------------------------------------------------------------------------------
select public.start_or_get_checkin() as ch \gset
select :'ch'::jsonb ->> 'id' as c2 \gset
select is(jsonb_array_length(:'ch'::jsonb -> 'cards'), 7, 'M1: the next check-in asks about it');
select throws_ok(format($$select public.extend_experiment(%L, %L)$$, :'exp', :'c2'), 'P0001', 'FLOVE:NOT_FOUND', 'L2: not before it is open');
select public.answer_checkin(:'c2', tests.say_all(:'ch', 4), true);
select tests.authenticate_as(:'a');
select is((public.answer_checkin(:'c2', tests.say_all(:'ch', 4), true) #>> '{experiment,extendable}')::boolean, true, 'L2: then one more week is offered');
select throws_ok(format($$select public.extend_experiment(%L, %L)$$, :'exp', :'cid'), 'P0001', 'FLOVE:NOT_FOUND', 'L2: not from a check-in that did not ask');
select public.extend_experiment(:'exp', :'c2');
select is((select (status, tried_before)::text from public.game_experiments where id = :'exp'), '(active,t)', 'L2: it runs again and we know that we tried it');
select is((public.learned_summary() #>> '{experiment,tried_before}')::boolean, true, 'L2: What we''ve learned knows it too');
select public.extend_experiment(:'exp', :'c2');
select is((select tried_before from public.game_experiments where id = :'exp'), true, 'L2: also when we both press it');
select tests.week_later(:'c2') from (select tests.week_later(:'cid')) x;
select public.start_or_get_checkin() as ch \gset
select is((public.get_checkin(:'c2') #>> '{experiment,extendable}')::boolean, false, 'L2: a newer check-in that asks takes over');
select throws_ok(format($$select public.extend_experiment(%L, %L)$$, :'exp', :'c2'), 'P0001', 'FLOVE:NOT_FOUND', 'L2: and the older one no longer can');

-- L3: a Same Page pick -------------------------------------------------------------------------------------------------
reset role;
select private.seed_game_deck('y-page', 'same_page', false, 90, 'standard', null, '{}', true, 'Y Page', 'd', 'h');
insert into public.game_prompts (deck_id, key, kind, depth, area, tone, measure, sort)
  select id, 'y_rank', 'rank', 1, 'fun', 'warm', 'preference', 1 from public.game_decks where key = 'y-page' returning id as pid \gset
insert into public.game_prompt_revisions (prompt_id, rev, kind, depth, area, tone, measure, ai_eligible, body)
  values (:'pid', 1, 'rank', 1, 'fun', 'warm', 'preference', true, '{"self": "Pick", "options": [{"key": "sea", "label": "By the sea"}, {"key": "city", "label": "A city"}, {"key": "home", "label": "At home"}, {"key": "hut", "label": "A hut"}]}')
  on conflict do nothing;
insert into public.game_rounds (couple_id, deck_id, type_key, mode, status, depth_cap, size, started_by, completed_at)
  select :'cpl', id, 'same_page', 'async', 'complete', 2, 1, :'a', now() from public.game_decks where key = 'y-page' returning id as page \gset
insert into public.game_round_prompts (round_id, position, prompt_id, rev) values (:'page', 1, :'pid', 1) returning id as rp \gset
insert into public.game_answers (round_prompt_id, user_id, role, value, passed, locale) values
  (:'rp', :'a', 'self', '{"top": ["sea", "city", "home"]}', false, 'en'), (:'rp', :'b', 'self', '{"top": ["hut", "sea", "home"]}', false, 'en');
select tests.authenticate_as(:'a');
select public.add_bucket_item('Whatever', 'same_page', 'y_rank:sea') as pick \gset
select is((select title from public.bucket_items where id = :'pick'), 'By the sea', 'L3: a shared pick takes its words from the card');
select throws_ok($$select public.add_bucket_item('A hut', 'same_page', 'y_rank:hut')$$, 'P0001', 'FLOVE:NOT_FOUND', 'L3: what only one of us picked is refused');
select throws_ok($$select public.add_bucket_item('x', 'same_page', 'y_rank:nope')$$, 'P0001', 'FLOVE:NOT_FOUND', 'L3: so is an option that is not there');
select throws_ok($$select public.add_bucket_item('x', 'same_page', 'y_rank')$$, 'P0001', 'FLOVE:NOT_FOUND', 'L3: and a card without one');

-- M3: cups belong to a couple ------------------------------------------------------------------------------------------
create temp table cup as select '{"time_together": 5, "kind_words": 1, "touch_or_voice": 1, "little_surprises": 1, "help_with_things": 1, "support_for_goals": 1, "play_and_laughter": 1}'::jsonb as scores;
select public.save_cup_result(scores) from cup;
select tests.authenticate_as(:'b');
select public.save_cup_result('{"time_together": 1, "kind_words": 5, "touch_or_voice": 1, "little_surprises": 1, "help_with_things": 1, "support_for_goals": 1, "play_and_laughter": 1}');
select is(public.cup_latest() #>> '{partner,top3,0}', 'time_together', 'M3: we see each other''s');
select public.unpair();
reset role;
select tests.make_couple(:'a', :'c', 'Europe/Berlin') as cpl2 \gset
select tests.authenticate_as(:'c');
select is((public.cup_latest() ->> 'partner_done')::boolean, false, 'M3: a new partner hears nothing of the old cup');
select public.save_cup_result('{"time_together": 1, "kind_words": 1, "touch_or_voice": 5, "little_surprises": 1, "help_with_things": 1, "support_for_goals": 1, "play_and_laughter": 1}');
select is(public.cup_latest() -> 'partner', 'null'::jsonb, 'M3: not after filling in their own either');
select tests.authenticate_as(:'a');
select is((public.cup_latest() -> 'mine', public.cup_latest() -> 'earlier')::text, '(null,[])', 'M3: and I start with an empty one');
select is(jsonb_array_length(public.save_cup_result('{"time_together": 1, "kind_words": 1, "touch_or_voice": 1, "little_surprises": 5, "help_with_things": 1, "support_for_goals": 1, "play_and_laughter": 1}') -> 'earlier'), 0, 'M3: earlier ones are not from before');

-- L4 -------------------------------------------------------------------------------------------------------------------
reset role;
delete from public.explore_content where key = 'cup';
select tests.authenticate_as(:'a');
select throws_ok($$select public.save_cup_result('{}')$$, 'P0001', 'FLOVE:NOT_FOUND', 'L4: no cup without its content');

-- The Test partner bot -------------------------------------------------------------------------------------------------
reset role;
select tests.create_user('y-bot@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is(public.dev_partner_act('late_checkin', '{}') ->> 'result', 'ok', 'the bot can have finished last week''s');
select is((public.extras_state() #>> '{late_checkin,partner_done_at}') is not null, true, 'H1: and it waits for me');
select is(public.dev_partner_act('late_checkin', '{}') ->> 'result', 'nothing_pending', 'once');
select (public.extras_state() #>> '{late_checkin,id}') as late \gset
select is((public.answer_checkin(:'late', '{"connected": {"n": 3}, "heard": {"n": 3}, "fun": {"n": 3}}', true) ->> 'open')::boolean, true, 'H1: I open it by finishing');

select public.start_or_get_checkin() ->> 'id' as mine \gset
select public.answer_checkin(:'mine', '{"connected": {"n": 3}, "heard": {"n": 3}, "fun": {"n": 3}}', true);
select tests.week_later(:'late'), tests.week_later(:'mine');
select is(public.dev_partner_status() -> 'pending' ? 'do_checkin', true, 'H1: mine from last week waits for the bot');
select public.dev_partner_act('do_checkin', '{}');
select is((public.get_checkin(:'mine') ->> 'open')::boolean, true, 'H1: which finishes that one first');

select * from finish();
rollback;

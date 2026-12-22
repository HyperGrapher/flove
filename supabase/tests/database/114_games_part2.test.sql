-- M15: Same Page, Wish List and Grow Together (docs/plan/M15-explore-games-2.md): values, results, the check-up's draw and
-- monthly limit, experiments, the pause word, What we've learned and the charts. Privacy is in 113.
begin;
select plan(55);

select tests.create_user('p2-a@example.test', 'Ada') as a \gset
select tests.create_user('p2-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset

select private.seed_game_deck('r-page', 'same_page', false, 90, 'standard', null, '{}', true, 'R Page', 'd', 'h');
select private.seed_game_deck('r-talk', 'grow_together', false, 91, 'standard', null, '{}', true, 'R Talk', 'd', 'h');
select private.seed_game_deck('r-check', 'grow_together', false, 90, 'checkup', null, '{}', true, 'R Check', 'd', 'h');
select private.seed_game_deck('r-wish', 'wish_list', false, 90, 'standard', null, '{}', true, 'R Wish', 'd', 'h');
select private.seed_game_deck('r-know', 'know_me', false, 90, 'standard', null, '{}', true, 'R Know', 'd', 'h');
create function tests.sp(p_deck text, p_key text, p_n int, p_kind text, p_depth int, p_body jsonb, p_stage text[] default '{}', p_special text default null, p_area text default 'shared_dreams') returns void
language sql as $$
  select private.seed_game_prompt(p_deck, p_key, p_n, p_kind, p_depth, p_area, null, 'warm', 'preference', 'normal', true, p_stage, true, p_special, true,
    p_body, md5(p_key || p_body::text))
$$;
select tests.sp('r-page', 's' || n, n, 'scale', 2, jsonb_build_object('self', 'S' || n, 'low', 'L', 'high', 'H')) from generate_series(1, 4) n;
select tests.sp('r-page', 'r' || n, 4 + n, 'rank', 2, '{"self": "R", "options": [{"key": "a", "label": "A"}, {"key": "b", "label": "B"}, {"key": "c", "label": "C"}, {"key": "d", "label": "D"}, {"key": "e", "label": "E"}]}') from generate_series(1, 2) n;
select tests.sp('r-talk', 'c' || n, n, 'choice', 2, '{"self": "C", "options": [{"key": "x", "label": "X"}, {"key": "y", "label": "Y"}]}') from generate_series(1, 3) n;
select tests.sp('r-talk', 't_word', 4, 'text', 2, '{"self": "A word?"}', '{}', 'pause_word');
select tests.sp('r-check', 'a' || n, 20 - n, 'area_rating', 2, jsonb_build_object('self', 'Area ' || n, 'icon', 'heart'), '{}', null, 'support') from generate_series(1, 9) n;
select tests.sp('r-check', 'a_away', 30, 'area_rating', 2, '{"self": "Closeness while apart", "icon": "plane"}', '{long_distance}', null, 'distance');
select tests.sp('r-wish', 'w' || n, n, 'consent', 1, jsonb_build_object('self', 'Wish ' || n, 'icon', 'heart'), '{}', null, 'affection') from generate_series(1, 5) n;
select tests.sp('r-know', 'k' || n, n, 'scale', 1, '{"self": "S", "guess": "G"}', '{}', null, 'love_map') from generate_series(1, 4) n;

create function tests.pid(p_round uuid, p_key text) returns uuid language sql security definer as $$
  select rp.id from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = p_round and p.key = p_key
$$;
create function tests.verdict(p_round uuid, p_key text) returns text language sql security definer as $$
  select i ->> 'verdict' from public.game_results g, jsonb_array_elements(g.summary -> 'items') i where g.round_id = p_round and i ->> 'id' = tests.pid(p_round, p_key)::text
$$;
create function tests.say(p_round uuid, p_values jsonb) returns void language sql as $$
  select public.answer(tests.pid(p_round, v.key), 'self', v.value) from jsonb_each(p_values) v
$$;
grant execute on all functions in schema tests to authenticated;

-- Values ---------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.start_round('r-page', 'live')$$, 'P0001', 'FLOVE:INVALID:mode', 'Same Page is not played live');
select public.start_round('r-page') as p \gset
select is((select size::int from public.game_rounds where id = :'p'), 6, 'a short deck is played whole');
select throws_ok(format($$select public.answer(%L, 'self', '{"top": ["a", "b"]}')$$, tests.pid(:'p', 'r1')), 'P0001', 'FLOVE:INVALID:value', 'a rank needs three');
select throws_ok(format($$select public.answer(%L, 'self', '{"top": ["a", "b", "b"]}')$$, tests.pid(:'p', 'r1')), 'P0001', 'FLOVE:INVALID:value', 'three different ones');
select throws_ok(format($$select public.answer(%L, 'self', '{"top": ["a", "b", "q"]}')$$, tests.pid(:'p', 'r1')), 'P0001', 'FLOVE:INVALID:value', 'that were offered');
select throws_ok(format($$select public.answer(%L, 'self', '{"top": "abc"}')$$, tests.pid(:'p', 'r1')), 'P0001', 'FLOVE:INVALID:value', 'as a list');
reset role;
select is(private.check_game_value('rank', '{"options": [{"key": "a"}, {"key": "b"}, {"key": "c"}]}', '{"top": ["c", "a", "b"], "x": 1}'), '{"top": ["c", "a", "b"]}', 'the order is kept, extras are dropped');
select throws_ok($$select private.check_game_value('consent', '{}', '{"consent": "sure"}')$$, 'P0001', 'FLOVE:INVALID:value', 'yes, maybe or no');
select throws_ok($$select private.check_game_value('area_rating', '{}', '{"n": 5}')$$, 'P0001', 'FLOVE:INVALID:value', 'four warm steps');

-- Same Page ------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select tests.say(:'p', '{"s1": {"n": 2}, "s2": {"n": 2}, "s3": {"n": 1}, "s4": {"n": 1}, "r1": {"top": ["a", "b", "c"]}, "r2": {"top": ["a", "b", "c"]}}');
select public.finish_turn(:'p');
select tests.authenticate_as(:'b');
select tests.say(:'p', '{"s1": {"n": 2}, "s2": {"n": 3}, "s3": {"n": 3}, "s4": {"n": 5}, "r1": {"top": ["b", "e", "a"]}, "r2": {"top": ["c", "d", "e"]}}');
select public.finish_turn(:'p');
select is((select array_agg(tests.verdict(:'p', k) order by n) from unnest(array['s1', 's2', 's3', 's4', 'r1', 'r2']) with ordinality u(k, n)),
  array['aligned', 'aligned', 'chat', 'chat', 'aligned', 'chat'], 'aligned within one step, or with two shared picks');
select is((select (summary ->> 'count', summary ->> 'total')::text from public.game_results where round_id = :'p'), '(3,6)', 'three of six');
select is((select summary ->> 'gap' from public.game_results where round_id = :'p'), tests.pid(:'p', 's4')::text, 'the widest slider is the one worth a chat');
select is((public.get_round(:'p') #>> array['prompts', '0', 'theirs', 'self', 'value']) is not null, true, 'Same Page shows both answers after the reveal');
select public.delete_my_answer(tests.pid(:'p', 's4'));
select is((select summary ->> 'gap' from public.game_results where round_id = :'p'), tests.pid(:'p', 's3')::text, 'without it the next gap');
select public.delete_my_answer(tests.pid(:'p', 's3'));
select is((select summary ->> 'gap' from public.game_results where round_id = :'p'), tests.pid(:'p', 'r2')::text, 'then the rank with one shared pick');

-- Talk decks and the pause word ----------------------------------------------------------------------------------------
select public.start_round('r-talk') as t \gset
select tests.say(:'t', '{"c1": {"option": "x"}, "c2": {"option": "x"}, "c3": {"option": "y"}, "t_word": {"text": "Pineapple"}}');
select is(public.finish_turn(:'t'), 'active', 'a talk deck needs no wish');
select throws_ok(format($$select public.set_growth(%L, 'c1', 'x')$$, :'t'), 'P0001', 'FLOVE:INVALID:round', 'and takes none');
select tests.authenticate_as(:'a');
select tests.say(:'t', '{"c1": {"option": "x"}, "c2": {"option": "y"}, "c3": {"option": "y"}, "t_word": {"text": "Banana"}}');
select public.finish_turn(:'t');
select is((select summary - 'items' from public.game_results where round_id = :'t'), jsonb_build_object('count', 2, 'total', 3, 'gap', tests.pid(:'t', 'c2')), 'two of three choices the same, texts are not counted');
select is(tests.verdict(:'t', 't_word'), 'both', 'both wrote a word');
select throws_ok($$select public.set_pause_word('   ')$$, 'P0001', 'FLOVE:INVALID:pause_word', 'a pause word is not empty');
select throws_ok($$select public.set_pause_word(repeat('a', 31))$$, 'P0001', 'FLOVE:INVALID:pause_word', 'nor longer than 30');
select is(public.set_pause_word(' Banana '), 'Banana', 'Use this one');
select tests.authenticate_as(:'b');
select is(public.get_round(:'t') ->> 'pause_word', 'Banana', 'both see it');
select is(public.set_pause_word('Pineapple'), 'Pineapple', 'and either can change it');
select is((select count(*)::int from public.game_couple_prefs), 1, 'one word per couple');
select throws_ok($$update public.game_couple_prefs set pause_word = 'x'$$, '42501', null, 'only through the function');

-- Check-up: draw and the monthly limit ---------------------------------------------------------------------------------
select public.set_game_comfort(1);
select is((select (d ->> 'opens_at')::int from jsonb_array_elements(public.explore_state() -> 'decks') d where d ->> 'key' = 'r-page'), 2, 'a deck above the shared level says where it opens');
select is((select d ->> 'free_from' from jsonb_array_elements(public.explore_state() -> 'decks') d where d ->> 'key' = 'r-check'), null, 'the check-up of this month is open');
select public.start_round('r-check') as g \gset
select is((select size::int from public.game_rounds where id = :'g'), 9, 'every area that fits us, at any comfort level');
select is((select array_agg(p.key order by rp.position) from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'g'),
  array['a9', 'a8', 'a7', 'a6', 'a5', 'a4', 'a3', 'a2', 'a1'], 'in the deck''s order, without the one for long distance');
select throws_ok(format($$select public.set_growth(%L, 'a_away', 'x')$$, :'g'), 'P0001', 'FLOVE:INVALID:focus_area', 'an area of this round');
select throws_ok(format($$select public.set_growth(%L, 'a1', '  ')$$, :'g'), 'P0001', 'FLOVE:INVALID:wish', 'a wish has words');
select throws_ok(format($$select public.set_growth(%L, 'a1', repeat('a', 201))$$, :'g'), 'P0001', 'FLOVE:INVALID:wish', 'at most 200 characters');
select public.end_round(:'g');
select lives_ok($$select public.start_round('r-check')$$, 'an ended check-up gives the month back');
select id as g from public.game_rounds where status = 'active' \gset
-- both rate most areas low and pick the same one
select public.answer(tests.pid(:'g', 'a' || n), 'self', jsonb_build_object('n', case when n <= 2 then 1 else 4 end)) from generate_series(1, 9) n;
select public.set_growth(:'g', 'a3', ' had a weekly walk ');
select public.finish_turn(:'g');
select throws_ok(format($$select public.start_experiment(%L, %L)$$, :'g', :'b'), 'P0001', 'FLOVE:INVALID:status', 'no experiment before the reveal');
select tests.authenticate_as(:'a');
select public.answer(tests.pid(:'g', 'a' || n), 'self', jsonb_build_object('n', case when n = 1 then 2 else 3 end)) from generate_series(1, 9) n;
select public.set_growth(:'g', 'a3', 'cooked on Fridays');
select public.finish_turn(:'g');
select is((select summary - 'items' from public.game_results where round_id = :'g'), '{"count": 1, "total": 9, "match": true, "gentle": true}', 'one strength, the same area, and the gentle flag');
select throws_ok($$select public.start_round('r-check')$$, 'P0001', 'FLOVE:LIMIT:grow_monthly', 'one check-up a month without Premium');
select is((select (d ->> 'free_from')::date from jsonb_array_elements(public.explore_state() -> 'decks') d where d ->> 'key' = 'r-check'),
  (date_trunc('month', now() at time zone 'Europe/Berlin') + interval '1 month')::date, 'and the deck says when the next one opens');
reset role;
update public.game_rounds set created_at = created_at - interval '32 days' where id = :'g';
select is((select private.game_checkup_free_from(d, :'cpl') from public.game_decks d where d.key = 'r-check'), null, 'a new month opens it again');
update public.game_rounds set created_at = created_at + interval '32 days' where id = :'g';

-- Experiments ----------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.start_experiment(%L, %L)$$, :'g', gen_random_uuid()), 'P0001', 'FLOVE:NOT_FOUND', 'the wish of one of us two');
select public.start_experiment(:'g', :'b') as e1 \gset
select is(public.start_experiment(:'g', :'b'), :'e1'::uuid, 'tapping twice is one experiment');
select is((select (title, ends_on - starts_on)::text from public.game_experiments where id = :'e1'), '("had a weekly walk",6)', 'the wish as it was written, for seven days');
select is((select payload ->> 'area_title' from public.feed_events where type = 'game_experiment_set'), 'Area 3', 'one feed row that names the area');
select unalike((select payload::text from public.feed_events where type = 'game_experiment_set'), '%weekly walk%', 'not the wish');
select tests.authenticate_as(:'b');
select public.set_experiment_status(:'e1', 'not_tried');
select is(public.learned_summary() #>> '{experiment,status}', 'not_tried', 'Not yet keeps the experiment');
select public.start_experiment(:'g', :'a') as e2 \gset
select is((select status from public.game_experiments where id = :'e1'), 'changed', 'Change it replaces it');
select public.set_experiment_status(:'e2', 'tried');
select is((public.learned_summary() #>> '{experiment,title}') || ' ' || (public.learned_summary() #>> '{experiment,status}'), 'cooked on Fridays tried', 'Yes, we did');
select throws_ok(format($$select public.set_experiment_status(%L, 'tried')$$, :'e1'), 'P0001', 'FLOVE:NOT_FOUND', 'a replaced experiment is closed');
reset role;
select is((select count(*)::int from public.notification_outbox where kind = 'game_experiment_set'), 0, 'an experiment sends no push');

-- What we've learned and the charts ------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.start_round('r-know') as k \gset
select public.answer(tests.pid(:'k', 'k' || n), r, '{"n": 3}') from generate_series(1, 4) n, unnest(array['self', 'guess']) r;
select public.finish_turn(:'k');
select tests.authenticate_as(:'b');
select public.answer(tests.pid(:'k', 'k' || n), r, jsonb_build_object('n', case when r = 'guess' and n = 1 then 5 else 3 end)) from generate_series(1, 4) n, unnest(array['self', 'guess']) r;
select public.finish_turn(:'k');
select is(public.learned_summary() -> 'areas' -> 'love_map', '{"explored": 4, "same": 7, "total": 8}', 'the love map: cards explored and guesses in sync');
select is((public.learned_summary() ->> 'strength_count')::int, 1, 'free couples see the counts');
select is(public.learned_summary() -> 'learned' = 'null'::jsonb and public.learned_summary() -> 'wishes' = 'null'::jsonb and public.learned_summary() -> 'strengths' = 'null'::jsonb
  and public.game_history() -> 'timeline' = 'null'::jsonb, true, 'the lists and charts are Premium');
reset role;
update public.couples set premium_source = 'test' where id = :'cpl';
select tests.authenticate_as(:'b');
select is((public.learned_summary() #>> '{learned,0,about}'), :'a', 'Premium shows what I learned about my partner');
select is(public.game_history() -> 'timeline' -> 'by_type', '{"know_me": 1, "same_page": 1, "grow_together": 2}', 'and the rounds by type');
select lives_ok($$select public.start_round('r-check')$$, 'and a second check-up this month');
select * from finish();
rollback;

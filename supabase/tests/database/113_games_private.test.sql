-- M15: what stays private in Wish List and Grow Together (docs/design/13-explore-games.md 4.6, 4.7, D-G07). A partner can
-- never read my wishes that are not shared, nor any of my ratings: not in the table, get_round, history, results, feed
-- payloads, pushes or What we've learned; not before, not after the reveal, not after we part.
begin;
select plan(30);

select tests.create_user('priv-a@example.test', 'Ada') as a \gset
select tests.create_user('priv-b@example.test', 'Ben') as b \gset
select tests.create_user('priv-x@example.test', 'Xena') as x \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset

select private.seed_game_deck('q-wish', 'wish_list', false, 90, 'standard', null, '{}', true, 'Q Wish', 'd', 'h');
select private.seed_game_deck('q-check', 'grow_together', false, 90, 'checkup', null, '{}', true, 'Q Check', 'd', 'h');
select private.seed_game_prompt('q-wish', 'qw' || n, n, 'consent', 1, 'affection', null, 'warm', 'preference', 'consent', false, '{}', false, null, true,
  jsonb_build_object('self', 'Wish ' || n, 'icon', 'heart'), 'h' || n) from generate_series(1, 4) n;
select private.seed_game_prompt('q-check', 'qc' || n, n, 'area_rating', 2, 'support', null, 'growth', 'satisfaction', 'normal', false, '{}', true, null, true,
  jsonb_build_object('self', 'Area ' || n, 'icon', 'heart'), 'h' || n) from generate_series(1, 8) n;

create function tests.pid(p_round uuid, p_key text) returns uuid language sql security definer as $$
  select rp.id from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = p_round and p.key = p_key
$$;
-- everything the app can read about a round and the couple, as one text
create function tests.all_of(p_round uuid) returns text language sql as $$
  select concat_ws(' ', public.get_round(p_round), public.game_history(), public.explore_state(), public.learned_summary(),
    (select jsonb_agg(f.payload) from public.feed_events f), (select jsonb_agg(g.summary) from public.game_results g))
$$;
grant execute on all functions in schema tests to authenticated;

-- Wish List ------------------------------------------------------------------------------------------------------------
-- Ada: yes, yes, maybe, no.  Ben: yes, no, yes, maybe.  Shared: the first only.
select tests.authenticate_as(:'a');
select public.start_round('q-wish') as w \gset
select public.answer(tests.pid(:'w', 'qw1'), 'self', '{"consent": "yes"}');
select public.answer(tests.pid(:'w', 'qw2'), 'self', '{"consent": "yes"}');
select public.answer(tests.pid(:'w', 'qw3'), 'self', '{"consent": "maybe"}');
select public.answer(tests.pid(:'w', 'qw4'), 'self', '{"consent": "no"}');
select public.finish_turn(:'w');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_answers), 0, 'before I answer I read none of the wishes');
select unalike(tests.all_of(:'w'), '%"consent": "%', 'nor through any function');
select public.answer(tests.pid(:'w', 'qw1'), 'self', '{"consent": "yes"}');
select public.answer(tests.pid(:'w', 'qw2'), 'self', '{"consent": "no"}');
select public.answer(tests.pid(:'w', 'qw3'), 'self', '{"consent": "yes"}');
select public.answer(tests.pid(:'w', 'qw4'), 'self', '{"consent": "maybe"}');
select is(public.finish_turn(:'w'), 'complete', 'both have finished');

select is((select count(*)::int from public.game_answers where user_id = :'a'), 0, 'after the reveal the table still shows none of theirs');
select is((select count(*)::int from public.game_answers where user_id = :'b'), 4, 'only mine');
select is((select count(*)::int from jsonb_array_elements(public.get_round(:'w') -> 'prompts') c where c -> 'theirs' <> '{}'), 0, 'get_round shows none of theirs, not even the shared one');
select is((select summary from public.game_results where round_id = :'w'),
  jsonb_build_object('count', 1, 'total', 4, 'items', jsonb_build_array(jsonb_build_object('id', tests.pid(:'w', 'qw1'), 'verdict', 'both'))),
  'the results hold the shared yes and nothing else');
select tests.authenticate_as(:'a');
select is((select summary from public.game_results where round_id = :'w') ->> 'count', '1', 'the same for the other side');
select is((select count(*)::int from public.game_answers where user_id = :'b'), 0, 'who reads none of mine either');
select unalike((select string_agg(f.payload::text, ' ') from public.feed_events f), '%Wish %', 'no wish in a feed row');
reset role;
select unalike((select coalesce(string_agg(o::text, ' '), '') from public.notification_outbox o), '%Wish %', 'nor in a push');

-- a taken-back yes stops being shared
select tests.authenticate_as(:'b');
select public.delete_my_answer(tests.pid(:'w', 'qw1'));
select is((select summary ->> 'count' from public.game_results where round_id = :'w'), '0', 'deleting my yes takes the shared wish away');
select is((public.explore_state() #>> '{story,wishes}')::int, 0, 'from the story too');

-- Check-up -------------------------------------------------------------------------------------------------------------
-- Ada: 1 2 3 4 1 1 1 1.  Ben: 2 3 1 4 2 2 2 2.  Strengths: 1, 5, 6, 7, 8.
select tests.authenticate_as(:'a');
select public.start_round('q-check') as g \gset
select public.answer(tests.pid(:'g', 'qc' || n), 'self', jsonb_build_object('n', (array[1, 2, 3, 4, 1, 1, 1, 1])[n])) from generate_series(1, 8) n;
select throws_ok(format($$select public.finish_turn(%L)$$, :'g'), 'P0001', 'FLOVE:INVALID:growth', 'a check-up needs its wish');
select public.set_growth(:'g', 'qc4', 'talked on Sundays');
select public.finish_turn(:'g');
select throws_ok(format($$select public.set_growth(%L, 'qc1', 'other')$$, :'g'), 'P0001', 'FLOVE:INVALID:locked', 'and the wish is fixed once I finished');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_growth), 0, 'the partner''s wish is sealed until I finish');
select is(public.get_round(:'g') #> '{growth,theirs}', null, 'in get_round too');
select unalike(tests.all_of(:'g'), '%talked on Sundays%', 'and everywhere else');
select public.answer(tests.pid(:'g', 'qc' || n), 'self', jsonb_build_object('n', (array[2, 3, 1, 4, 2, 2, 2, 2])[n])) from generate_series(1, 8) n;
select public.set_growth(:'g', 'qc2', 'cooked together');
select is((select count(*)::int from public.game_growth), 1, 'my own is mine to read');
select is(public.finish_turn(:'g'), 'complete', 'both rated');
select is((select count(*)::int from public.game_growth), 2, 'now both wishes are readable');
select is((select count(*)::int from public.game_answers where user_id = :'a'), 0, 'the ratings are not');
select is((select count(*)::int from jsonb_array_elements(public.get_round(:'g') -> 'prompts') c where c -> 'theirs' <> '{}'), 0, 'nor in get_round');
select is((select array_agg(k order by k) from public.game_results r, jsonb_object_keys(r.summary) k where r.round_id = :'g'),
  array['count', 'gentle', 'items', 'match', 'total'], 'the results name no rating');
select is((select array_agg(distinct p.key order by p.key) from public.game_results r cross join jsonb_array_elements(r.summary -> 'items') i
           join public.game_round_prompts rp on rp.id = (i ->> 'id')::uuid join public.game_prompts p on p.id = rp.prompt_id where r.round_id = :'g'),
  array['qc1', 'qc5', 'qc6', 'qc7', 'qc8'], 'strengths are only areas both rated Thriving or Good');
select is((select (summary ->> 'match')::boolean or (summary ->> 'gentle')::boolean from public.game_results where round_id = :'g'), false, 'two different areas, and no gentle note');

-- A stranger, and after we part ----------------------------------------------------------------------------------------
select tests.authenticate_as(:'x');
select is((select count(*)::int from public.game_growth) + (select count(*)::int from public.game_experiments) + (select count(*)::int from public.game_couple_prefs), 0, 'a stranger reads nothing');
reset role;
update public.couples set status = 'ended', ended_at = now() where id = :'cpl';
update public.couple_members set left_at = now() where couple_id = :'cpl';
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_answers where user_id = :'a'), 0, 'after we part the answers stay private');
select is((select count(*)::int from public.game_growth where user_id = :'a'), 0, 'and the wishes are no longer shared');
select throws_ok(format($$select public.get_round(%L)$$, :'g'), 'P0001', 'FLOVE:NOT_PAIRED', 'the round is closed');
select * from finish();
rollback;

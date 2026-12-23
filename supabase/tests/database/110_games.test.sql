-- M14: Explore and games (docs/plan/M14-explore-games.md, docs/design/02-backend.md 4.10, 13-explore-games.md). Covers:
-- who can read what (member, stranger, partner before and after the reveal), immutable revisions, the seed against admin
-- edits, starting and drawing (premium, one open round, shared comfort, guess_safe, sensitive, unseen first, stages, area
-- spread, rungs, a used-up deck, too few prompts), answer rules, per-prompt reveals, finishing with events and pushes,
-- results of the four types, deleting an answer, nudges, ending, history limits, Explore's counts and the bot.
begin;
select plan(118);

select tests.create_user('games-a@example.test', 'Ada') as a \gset
select tests.create_user('games-b@example.test', 'Ben') as b \gset
select tests.create_user('games-c@example.test', 'Cem') as c \gset
select tests.create_user('games-d@example.test', 'Dora') as d \gset
select tests.create_user('games-x@example.test', 'Xena') as x \gset
select tests.create_user('games-e@example.test', 'Eve') as e \gset
-- one type is put on hold here: the app must not be able to start it
update public.game_types set active = false where key = 'wish_list';
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset
select tests.make_couple(:'c', :'d', 'Europe/Istanbul') as other \gset
update public.profiles set is_tester = true where id = :'e';

-- Fixture decks (their own keys, so the seeded content can change without touching these tests).
select private.seed_game_deck('t-know', 'know_me', false, 90, 'standard', null, '{}', true, 'Test Know', 'd', 'h1');
select private.seed_game_deck('t-pair', 'this_or_that', false, 90, 'standard', null, '{}', true, 'Test Pair', 'd', 'h1');
select private.seed_game_deck('t-who', 'most_likely', false, 90, 'standard', null, '{}', true, 'Test Who', 'd', 'h1');
select private.seed_game_deck('t-deep', 'deep_talk', false, 90, 'standard', null, '{}', true, 'Test Deep', 'd', 'h1');
select private.seed_game_deck('t-prem', 'most_likely', true, 91, 'standard', null, '{}', true, 'Test Premium', 'd', 'h1');
select private.seed_game_deck('t-tiny', 'most_likely', false, 92, 'standard', null, '{}', true, 'Test Tiny', 'd', 'h1');
select private.seed_game_deck('t-wish', 'wish_list', false, 90, 'standard', null, '{}', true, 'Test Wish', 'd', 'h1');

create function tests.seed(p_deck text, p_key text, p_n int, p_kind text, p_depth int, p_area text, p_body jsonb,
  p_sens text default 'normal', p_safe boolean default true, p_stage text[] default '{}', p_tone text default 'playful') returns void
language sql as $$
  select private.seed_game_prompt(p_deck, p_key, p_n, p_kind, p_depth, p_area, null, p_tone, 'preference', p_sens, p_safe,
    p_stage, true, null, true, p_body, md5(p_key || p_body::text))
$$;
-- 12 Know Me prompts: k1..k7 choice, k8..k12 scale; four areas, three each. love_map holds two scale prompts (k8, k12)
-- and gives two of its three, so every round has both kinds, whatever the draw (with one each, 1 in 81 had no scale).
select tests.seed('t-know', 'k' || n, n, case when n <= 7 then 'choice' else 'scale' end, 1,
  (array['love_map', 'support', 'fun_play', 'everyday_life'])[1 + n % 4],
  case when n <= 7 then '{"self": "S", "guess": "G", "options": [{"key": "x", "label": "X"}, {"key": "y", "label": "Y"}, {"key": "z", "label": "Z"}]}'::jsonb
       else '{"self": "S", "guess": "G"}'::jsonb end)
from generate_series(1, 12) n;
select tests.seed('t-know', 'k_unsafe', 13, 'choice', 1, 'love_map', '{"self": "S", "guess": "G", "options": [{"key": "x", "label": "X"}, {"key": "y", "label": "Y"}]}', 'normal', false);
select tests.seed('t-know', 'k_sensitive', 14, 'scale', 1, 'love_map', '{"self": "S", "guess": "G"}', 'sensitive');
select tests.seed('t-pair', 'p' || n, n, 'choice', 1, 'fun_play', '{"self": "Mode:", "options": [{"key": "l", "label": "L"}, {"key": "r", "label": "R"}]}')
from generate_series(1, 12) n;
select tests.seed('t-who', 'w' || n, n, 'who', 1, 'fondness', '{"self": "…sing"}') from generate_series(1, 6) n;
select tests.seed('t-prem', 'pr' || n, n, 'who', 1, 'fondness', '{"self": "…sing"}') from generate_series(1, 10) n;
select tests.seed('t-tiny', 'ti' || n, n, 'who', case when n <= 3 then 1 else 3 end, 'fondness', '{"self": "…sing"}') from generate_series(1, 6) n;
select tests.seed('t-deep', 'd' || n, n, 'text', 1 + (n - 1) / 4, 'love_map', '{"self": "Tell me"}') from generate_series(1, 12) n;

-- Plays every card of a round as the signed-in user: a fixed answer per kind.
create function tests.play(p_round uuid, p_choice text default 'x', p_n int default 3, p_who text default 'me', p_text text default 'hello') returns void
language plpgsql as $$
declare c jsonb; r text;
begin
  for c in select * from jsonb_array_elements(public.get_round(p_round) -> 'prompts') loop
    foreach r in array case when public.get_round(p_round) ->> 'type' = 'know_me' then array['self', 'guess'] else array['self'] end loop
      perform public.answer((c ->> 'id')::uuid, r, case c ->> 'kind'
        when 'choice' then jsonb_build_object('option', p_choice) when 'scale' then jsonb_build_object('n', p_n)
        when 'who' then jsonb_build_object('who', p_who) else jsonb_build_object('text', p_text) end);
    end loop;
  end loop;
end $$;
-- The n-th card's id.
create function tests.card(p_round uuid, p_n int) returns uuid language sql as $$
  select (public.get_round(p_round) -> 'prompts' -> (p_n - 1) ->> 'id')::uuid
$$;
grant execute on all functions in schema tests to authenticated;

-- Content: revisions, the seed, admin edits ----------------------------------------------------------------------------
select is((select count(*)::int from public.game_prompt_revisions v join public.game_prompts p on p.id = v.prompt_id where p.key = 'k1'), 1, 'a new prompt has one revision');
select throws_ok($$update public.game_prompt_revisions set body = '{}' where rev = 1$$, 'P0001', 'FLOVE:INVALID:revision_immutable', 'a revision cannot be changed');
select throws_ok($$delete from public.game_prompt_revisions$$, 'P0001', 'FLOVE:INVALID:revision_immutable', 'a revision cannot be deleted');
select tests.seed('t-who', 'w1', 1, 'who', 1, 'fondness', '{"self": "…sing"}');
select is((select rev from public.game_prompts where key = 'w1'), 1, 'seeding the same text again changes nothing');
select tests.seed('t-who', 'w1', 1, 'who', 1, 'fondness', '{"self": "…sing loudly"}');
select is((select rev from public.game_prompts where key = 'w1'), 2, 'a changed seed text is a new revision');
select is((select v.body ->> 'self' from public.game_prompt_revisions v join public.game_prompts p on p.id = v.prompt_id where p.key = 'w1' and v.rev = 1), '…sing', 'and the old revision keeps its text');
update public.game_prompts set admin_edited_at = now() where key = 'w2';
select tests.seed('t-who', 'w2', 2, 'who', 1, 'fondness', '{"self": "…overwritten"}');
select is((select rev from public.game_prompts where key = 'w2'), 1, 'the seed leaves a prompt edited in the admin panel alone');
update public.game_decks set admin_edited_at = now() where key = 't-tiny';
select private.seed_game_deck('t-tiny', 'most_likely', false, 92, 'standard', null, '{}', true, 'Overwritten', 'd', 'h2');
select is((select title from public.game_decks where key = 't-tiny'), 'Test Tiny', 'and a deck edited there too');

-- Who can read what, without a round -----------------------------------------------------------------------------------
select tests.authenticate_anon();
select throws_ok($$select count(*) from public.game_decks$$, '42501', null, 'signed-out visitors read nothing');
select tests.authenticate_as(:'x');
select ok((select count(*) > 0 from public.game_prompts), 'every signed-in user can read the catalog');
select throws_ok($$select public.explore_state()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'Explore needs a partner');
select throws_ok($$insert into public.game_prefs (user_id, comfort) values (auth.uid(), 3)$$, '42501', null, 'the app never writes tables');

-- Comfort --------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is((public.explore_state() ->> 'comfort')::int, 2, 'Personal is the default level');
select throws_ok($$select public.set_game_comfort(4)$$, 'P0001', 'FLOVE:INVALID:level', 'levels are 1 to 3');
select is(public.set_game_comfort(3), 2, 'my Deep alone does not raise the shared level');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_prefs), 0, 'the partner cannot read my level');
select is((public.explore_state() ->> 'my_comfort')::int, 2, 'and sees only their own and the shared one');
select is(public.set_game_comfort(1), 1, 'the lower level wins');

-- Starting -------------------------------------------------------------------------------------------------------------
select throws_ok($$select public.start_round('nope')$$, 'P0001', 'FLOVE:NOT_FOUND', 'an unknown deck');
select throws_ok($$select public.start_round('t-wish')$$, 'P0001', 'FLOVE:NOT_FOUND', 'a type that is not live cannot be started');
select throws_ok($$select public.start_round('t-know', 'later')$$, 'P0001', 'FLOVE:INVALID:mode', 'an unknown mode');
select throws_ok($$select public.start_round('t-prem')$$, 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'a premium deck needs Premium');
select throws_ok($$select public.start_round('t-tiny')$$, 'P0001', 'FLOVE:DECK_EMPTY', 'fewer than four prompts within the level: not yet');
select public.start_round('t-know') as kr \gset
select tests.authenticate_as(:'a');
select is(public.start_round('t-know'), :'kr'::uuid, 'one open round per deck: the partner joins the same one');
select is((select depth_cap::int from public.game_rounds where id = :'kr'), 1, 'the round is capped at the lower level');
select is((select size::int from public.game_rounds where id = :'kr'), 8, 'eight prompts in Know Me');
select is((select count(*)::int from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id
           where rp.round_id = :'kr' and p.key in ('k_unsafe', 'k_sensitive')), 0, 'no unsafe guess and nothing sensitive below Deep');
select is((select max(n)::int from (select count(*) as n from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id
           where rp.round_id = :'kr' group by p.area) s), 2, 'areas are spread: four areas, two prompts each');
select is((select count(*)::int from public.game_seen where round_id = :'kr'), 8, 'drawn prompts are seen');
select is(public.start_round('t-know', 'live'), :'kr'::uuid, 'Together now on an unplayed round is the same round');
select is((select mode from public.game_rounds where id = :'kr'), 'live', 'played live from then on');
reset role;
update public.game_rounds set mode = 'async' where id = :'kr';

-- Answering ------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select (select rp.id from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'kr' and p.kind = 'choice' order by rp.position limit 1) as kc \gset
select (select rp.id from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'kr' and p.kind = 'scale' order by rp.position limit 1) as ks \gset
select throws_ok(format($$select public.answer(%L, 'self', '{"option": "nope"}')$$, :'kc'), 'P0001', 'FLOVE:INVALID:value', 'an option that was not offered');
select throws_ok(format($$select public.answer(%L, 'self', '{"n": 3}')$$, :'kc'), 'P0001', 'FLOVE:INVALID:value', 'the wrong kind of value');
select throws_ok(format($$select public.answer(%L, 'self', '{"n": 6}')$$, :'ks'), 'P0001', 'FLOVE:INVALID:value', 'hearts go from 1 to 5');
select throws_ok(format($$select public.answer(%L, 'judge', '{"option": "x"}')$$, :'kc'), 'P0001', 'FLOVE:INVALID:role', 'an unknown role');
select lives_ok(format($$select public.answer(%L, 'self', '{"option": "x"}')$$, :'kc'), 'my answer');
select lives_ok(format($$select public.answer(%L, 'self', '{"option": "y"}')$$, :'kc'), 'can change while my turn is open');
select is((select value ->> 'option' from public.game_answers where round_prompt_id = :'kc' and role = 'self'), 'y', 'the last one counts');
select throws_ok(format($$select public.finish_turn(%L)$$, :'kr'), 'P0001', 'FLOVE:INVALID:unanswered', 'a turn ends with every prompt answered or passed');
select tests.authenticate_as(:'c');
select throws_ok(format($$select public.answer(%L, 'self', '{"option": "x"}')$$, :'kc'), 'P0001', 'FLOVE:NOT_FOUND', 'another couple cannot answer');
select throws_ok(format($$select public.get_round(%L)$$, :'kr'), 'P0001', 'FLOVE:NOT_FOUND', 'or open the round');
select is((select count(*)::int from public.game_rounds) + (select count(*)::int from public.game_round_prompts) + (select count(*)::int from public.game_round_players)
  + (select count(*)::int from public.game_answers) + (select count(*)::int from public.game_seen), 0, 'or read any of its tables');

-- Know Me: Ada says x everywhere (3 hearts), Ben says y (4 hearts) and guesses the same; one card passed -------------
select tests.authenticate_as(:'a');
select tests.play(:'kr', 'x', 3);
select is(public.finish_turn(:'kr'), 'active', 'finished first: the round stays open');
select is(public.finish_turn(:'kr'), 'active', 'finishing twice is harmless');
select throws_ok(format($$select public.answer(%L, 'self', '{"option": "x"}')$$, :'kc'), 'P0001', 'FLOVE:INVALID:locked', 'no changes after I finished');
reset role;
select is((select count(*)::int from public.feed_events where type = 'game_turn' and subject_id = :'kr' and actor_id = :'a'), 1, 'one "your turn" for the partner');
select is((select payload from public.feed_events where type = 'game_turn' and subject_id = :'kr'),
  jsonb_build_object('round_id', :'kr', 'type', 'know_me', 'deck', 't-know', 'title', 'Test Know'), 'with keys and the deck title, never an answer');
select is((select open_link || ' ' || collapse_key from public.notification_outbox where kind = 'game_turn' and user_id = :'b'),
  'flove://open/round/' || :'kr' || ' game:' || :'kr', 'the push opens the round');
select is((select kinds from public.couple_activity where couple_id = :'cpl' and user_id = :'a'), array['game'], 'a finished turn counts for the streak');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_answers), 0, 'before the reveal the partner reads no answers');
select is((public.get_round(:'kr') -> 'prompts' -> 0 -> 'theirs'), '{}'::jsonb, 'get_round gives none either');
select is((public.get_round(:'kr') ->> 'partner_done')::int, 8, 'only how far the other is');
select throws_ok(format($$select public.react(%L, 'love')$$, :'kc'), 'P0001', 'FLOVE:NOT_FOUND', 'a sealed card takes no reaction');
select throws_ok(format($$select public.post_thread_message('game', %L, 'hi')$$, :'kc'), 'P0001', 'FLOVE:NOT_FOUND', 'and no thread');
select tests.play(:'kr', 'y', 4);
select public.pass_prompt(:'kc');
select is(public.finish_turn(:'kr'), 'complete', 'the second to finish completes the round');
select is((select count(*)::int from public.game_answers where user_id = :'a'), 16, 'after the reveal the partner''s answers are readable');
select throws_ok($$select private_insights from public.game_answers$$, '42501', null, 'except the private flag');
select is((select passed from public.game_answers where round_prompt_id = :'kc' and user_id = :'b' and role = 'guess'), true, 'passing a Know Me card passes both roles');
reset role;
select (select count(*)::int from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'kr' and p.kind = 'scale') as scales \gset
select is((select (summary ->> 'total')::int from public.game_results where round_id = :'kr'), 14, 'passes do not count: 7 cards, 14 guesses');
select is((select (summary ->> 'count')::int from public.game_results where round_id = :'kr'), 2 * :scales, 'hearts one step apart are in sync');
select is((select (summary ->> 'close')::int from public.game_results where round_id = :'kr'), 2 * :scales, 'as "so close"');
select is((select jsonb_array_length(summary -> 'learned') from public.game_results where round_id = :'kr'), 14 - 2 * :scales, 'each miss is one thing learned');
select is((select sum((v ->> 'total')::int)::int from public.game_results, jsonb_each(summary -> 'areas') as t(k, v) where round_id = :'kr'), 14, 'areas add up to all guesses');
select is((select summary from public.game_results where round_id = :'kr'), private.game_results(:'kr'), 'computing the results again gives the same');
select is((select count(*)::int from public.notification_outbox where kind = 'game_finished' and user_id = :'a'), 1, '"ready to reveal" is pushed to the one who finished first');
select is((select count(*)::int from public.notification_outbox where kind = 'game_finished' and user_id = :'b'), 0, 'not to the one who just played');

-- The card afterwards: reactions, thread, deleting ----------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is(jsonb_array_length(public.explore_state() -> 'reveal'), 1, 'the round waits for my reveal');
select lives_ok(format($$select public.mark_revealed(%L)$$, :'kr'), 'opening it');
select is(jsonb_array_length(public.explore_state() -> 'reveal'), 0, 'clears it for me');
select tests.authenticate_as(:'b');
select is(jsonb_array_length(public.explore_state() -> 'reveal'), 1, 'not for my partner');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.react(%L, 'angry')$$, :'kc'), 'P0001', 'FLOVE:INVALID:reaction', 'four kind reactions only');
select public.react(:'kc', 'laugh'); select public.react(:'ks', 'love');
select public.post_thread_message('game', :'kc', 'Tell me more');
reset role;
select is((select count(*)::int from public.feed_events where type = 'game_reaction' and not silent), 1, 'several reactions make one feed row');
select is((select payload ->> 'round_id' from public.feed_events where type = 'thread_message' and subject_type = 'game'), :'kr', 'a thread row knows its round');
select is((select open_link from public.notification_outbox where kind = 'thread_message' and user_id = :'b'), 'flove://open/round/' || :'kr' || '/' || :'kc', 'and its push opens the card');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.thread_messages where subject_type = 'game'), 1, 'my partner can read the thread');
select throws_ok(format($$select public.delete_my_answer(%L, 'self')$$, :'kc'), 'P0001', 'FLOVE:NOT_FOUND', 'a passed card has nothing to delete');
select lives_ok(format($$select public.delete_my_answer(%L, 'self')$$, :'ks'), 'deleting my answer');
select tests.authenticate_as(:'a');
select is((select value from public.game_answers where round_prompt_id = :'ks' and user_id = :'b' and role = 'self'), null, 'removes it for both');
select is((select (summary ->> 'total')::int from public.game_results where round_id = :'kr'), 13, 'and the results are counted without it');
select lives_ok(format($$select public.set_answer_private(%L, 'self', true)$$, :'ks'), 'keep out of insights');
select is((select c -> 'mine' -> 'self' ->> 'private' from jsonb_array_elements(public.get_round(:'kr') -> 'prompts') c where c ->> 'id' = :'ks'), 'true', 'my own flag comes back to me');

-- Snapshots and the kind --------------------------------------------------------------------------------------------------
reset role;
select throws_ok(format($$select private.revise_prompt(%L, 'choice', 1, 'love_map', null, 'playful', 'preference', true, '{"self": "S", "options": [{"key": "new", "label": "N"}]}')$$,
  (select prompt_id from public.game_round_prompts where id = :'kc')), 'P0001', 'FLOVE:INVALID:prompt_kind', 'option keys are fixed once drawn');
select private.revise_prompt((select prompt_id from public.game_round_prompts where id = :'kc'), 'choice', 1, 'love_map', null, 'playful', 'preference', true,
  '{"self": "Edited", "guess": "G", "options": [{"key": "x", "label": "X2"}, {"key": "y", "label": "Y"}, {"key": "z", "label": "Z"}]}');
select tests.authenticate_as(:'a');
select is((select c -> 'body' ->> 'self' from jsonb_array_elements(public.get_round(:'kr') -> 'prompts') c where c ->> 'id' = :'kc'), 'S', 'an edited prompt still reads as it was asked');

-- Unseen first, then the oldest --------------------------------------------------------------------------------------------
select public.start_round('t-know') as kr2 \gset
select is((select count(*)::int from public.game_round_prompts n join public.game_round_prompts o on o.prompt_id = n.prompt_id and o.round_id = :'kr' where n.round_id = :'kr2'), 4, 'four fresh prompts were left: they all come, the rest repeats');
select public.end_round(:'kr2');
select is((select count(*)::int from public.game_seen s join public.game_prompts p on p.id = s.prompt_id where p.key like 'k%'), 8, 'ending an unplayed round gives its fresh prompts back');
select is((public.explore_state() -> 'open'), '[]'::jsonb, 'and it is gone');
select throws_ok(format($$select public.end_round(%L)$$, :'kr'), 'P0001', 'FLOVE:INVALID:status', 'a finished round stays');

-- Explore's counts ----------------------------------------------------------------------------------------------------------
select (select d from jsonb_array_elements(public.explore_state() -> 'decks') d where d ->> 'key' = 't-know') as deck \gset
select is((:'deck'::jsonb ->> 'total')::int, 14, 'total counts the active prompts');
select is((:'deck'::jsonb ->> 'seen')::int, 8, 'seen');
select is((:'deck'::jsonb ->> 'fresh')::int, 4, 'fresh: unseen and within the shared level');
select is((:'deck'::jsonb ->> 'new_since_last')::int, 0, 'nothing was added since the last round');
reset role;
select tests.seed('t-know', 'k_new', 15, 'scale', 1, 'novelty', '{"self": "S", "guess": "G"}');
update public.game_prompts set created_at = now() + interval '1 minute' where key = 'k_new';
select tests.authenticate_as(:'a');
select is((select (d ->> 'new_since_last')::int from jsonb_array_elements(public.explore_state() -> 'decks') d where d ->> 'key' = 't-know'), 1, 'a prompt added since then counts as new');
select is((select jsonb_array_length(q -> 'teasers') || ' ' || jsonb_array_length(q -> 'seen') || ' ' || (q ->> 'remaining') from public.deck_prompts('t-know') q), '3 8 4', 'the deck sheet: seen ones, three teasers and the rest as a number');

-- This or That and Who''s More Likely ----------------------------------------------------------------------------------------
select public.start_round('t-pair') as pr \gset
select tests.play(:'pr', 'l'); select public.finish_turn(:'pr');
select tests.authenticate_as(:'b');
select tests.play(:'pr', 'l'); select public.answer(tests.card(:'pr', 1), 'self', '{"option": "r"}'); select public.pass_prompt(tests.card(:'pr', 2)); select public.finish_turn(:'pr');
select is((select summary - 'items' from public.game_results where round_id = :'pr'), '{"count": 10, "total": 11, "debates": 1}'::jsonb, 'This or That: same picks and tiny debates');
select public.start_round('t-who') as wr \gset
select is((select size::int from public.game_rounds where id = :'wr'), 6, 'a small deck makes a shorter round');
select tests.play(:'wr', p_who => 'me'); select public.answer(tests.card(:'wr', 1), 'self', '{"who": "both"}'); select public.answer(tests.card(:'wr', 2), 'self', '{"who": "partner"}'); select public.finish_turn(:'wr');
select tests.authenticate_as(:'a');
select tests.play(:'wr', p_who => 'me'); select public.answer(tests.card(:'wr', 1), 'self', '{"who": "both"}'); select public.answer(tests.card(:'wr', 3), 'self', '{"who": "both"}'); select public.finish_turn(:'wr');
select is((select summary - 'items' from public.game_results where round_id = :'wr'), '{"count": 2, "total": 6, "both_me": 3, "differ": 1}'::jsonb, 'Who''s More Likely compares people, not words');
select is((select jsonb_path_query_array(summary, '$.items[*].verdict') from public.game_results where round_id = :'wr'), '["agree", "agree", "differ", "both_me", "both_me", "both_me"]'::jsonb, 'card by card');

-- Deep Talk opens card by card -------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'b'); select public.set_game_comfort(3);
select tests.authenticate_as(:'a');
select public.start_round('t-deep') as dr \gset
select is((select array_agg(p.depth::int order by rp.position) from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'dr'), array[1, 1, 2, 2, 3, 3], 'two prompts on each rung, lightest first');
select tests.card(:'dr', 1) as d1 \gset
select throws_ok(format($$select public.answer(%L, 'self', '{"text": "   "}')$$, :'d1'), 'P0001', 'FLOVE:INVALID:value', 'an empty text');
select public.answer(:'d1', 'self', '{"text": " Rain on a tent "}');
select public.answer(:'d1', 'self', '{"text": "Rain on a warm tent"}');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.game_answers where round_prompt_id = :'d1'), 0, 'their answer stays sealed until I wrote mine');
select public.answer(:'d1', 'self', '{"text": "Bread"}');
select is((select value ->> 'text' from public.game_answers where round_prompt_id = :'d1' and user_id = :'a'), 'Rain on a warm tent', 'then this card opens');
select throws_ok(format($$select public.answer(%L, 'self', '{"text": "Changed"}')$$, :'d1'), 'P0001', 'FLOVE:INVALID:locked', 'and is no longer editable');
select is((public.explore_state() -> 'open' -> 0 ->> 'opened')::int, 1, 'Explore knows one card is open');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.answer(%L, 'self', '{"text": "Changed"}')$$, :'d1'), 'P0001', 'FLOVE:INVALID:locked', 'for either of us');

-- Live Know Me: the partner''s own answer stays sealed until I guessed it ----------------------------------------------------------
select public.start_round('t-know', 'live') as lr \gset
select tests.card(:'lr', 1) as l1 \gset
select (select case when c ->> 'kind' = 'scale' then '{"n": 2}' else '{"option": "x"}' end from jsonb_array_elements(public.get_round(:'lr') -> 'prompts') c where c ->> 'id' = :'l1') as lv \gset
select public.answer(:'l1', 'self', :'lv'); select public.answer(:'l1', 'guess', :'lv');
select tests.authenticate_as(:'b');
select public.answer(:'l1', 'self', :'lv');
select is((select count(*)::int from public.game_answers where round_prompt_id = :'l1' and user_id = :'a'), 0, 'with only my own answer in, theirs is still what I have to guess');
select public.answer(:'l1', 'guess', :'lv');
select is((select count(*)::int from public.game_answers where round_prompt_id = :'l1' and user_id = :'a'), 2, 'after my guess the card opens');

-- Nudges ------------------------------------------------------------------------------------------------------------------------
-- a nudge needs my own turn handed over (review M14 L5, 115_games_review_m14)
reset role; update public.game_round_players set finished_at = now() where round_id = :'lr' and user_id = :'b'; select tests.authenticate_as(:'b');
select lives_ok(format($$select public.nudge_round(%L)$$, :'lr'), 'a nudge');
select throws_ok(format($$select public.nudge_round(%L)$$, :'lr'), 'P0001', 'FLOVE:LIMIT:nudge', 'once per round and day');
reset role;
update public.game_round_players set last_nudged_at = now() - interval '1 day' where round_id = :'lr';
select tests.authenticate_as(:'b');
select lives_ok(format($$select public.nudge_round(%L)$$, :'lr'), 'and again the next day');

-- History ---------------------------------------------------------------------------------------------------------------------------
reset role;
insert into public.game_rounds (couple_id, deck_id, type_key, mode, status, depth_cap, size, completed_at, premium_at_finish)
select :'cpl', (select id from public.game_decks where key = 't-pair'), 'this_or_that', 'async', 'complete', 1, 12, now() - make_interval(days => n), n = 12
from generate_series(1, 12) n;
select (select id from public.game_rounds where couple_id = :'cpl' and status = 'complete' and not coalesce(premium_at_finish, false) order by completed_at limit 1) as old \gset
select tests.authenticate_as(:'a');
select is((select jsonb_array_length(h -> 'rounds') || ' ' || (h ->> 'hidden') from public.game_history() h), '11 4', 'free: the last ten and what was finished with Premium');
select throws_ok(format($$select public.get_round(%L)$$, :'old'), 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'an older one needs Premium');
select is((select jsonb_array_length(public.game_history(type_key => 'know_me') -> 'rounds')), 1, 'filtered by type');
reset role; update public.couples set premium_source = 'test' where id = :'cpl';
select tests.authenticate_as(:'a');
select is((select jsonb_array_length(h -> 'rounds') || ' ' || (h ->> 'hidden') from public.game_history() h), '15 0', 'Premium sees everything');
select lives_ok($$select public.start_round('t-prem')$$, 'and starts premium decks');

-- Stages, the realtime channel, unpairing ---------------------------------------------------------------------------------------------
reset role;
select private.seed_game_deck('t-stage', 'most_likely', false, 93, 'standard', null, '{}', true, 'Test Stage', 'd', 'h1');
select tests.seed('t-stage', 'st' || n, n, 'who', 1, 'fondness', '{"self": "…sing"}', 'normal', true, case when n > 10 then array['living_together'] else '{}'::text[] end) from generate_series(1, 16) n;
select tests.authenticate_as(:'c');
select public.start_round('t-stage') as sr \gset
select is((select count(*)::int from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'sr' and cardinality(p.stage_tags) > 0), 0, 'prompts for another stage only come when the rest is used up');
select set_config('realtime.topic', 'games:' || :'other', true);
select lives_ok($$insert into realtime.messages (topic, extension, event, private) values (current_setting('realtime.topic'), 'broadcast', 'flip', true)$$, 'a couple can use its own channel');
select set_config('realtime.topic', 'games:' || :'cpl', true);
select throws_ok($$insert into realtime.messages (topic, extension, event, private) values (current_setting('realtime.topic'), 'broadcast', 'flip', true)$$, '42501', null, 'but not another couple''s');
select public.unpair();
reset role;
select is((select status from public.game_rounds where id = :'sr'), 'ended', 'unpairing ends open rounds');

select * from finish();
rollback;

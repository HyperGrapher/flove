-- Review of M15: reactions and threads only on shared cards (M1), the check-up's calendar month (M5), and the gentle
-- note over rated areas (L3).
begin;
select plan(17);

select tests.create_user('m15-a@example.test', 'Ada') as a \gset
select tests.create_user('m15-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset

select private.seed_game_deck('q-wish', 'wish_list', false, 90, 'standard', null, '{}', true, 'Q Wish', 'd', 'h');
select private.seed_game_deck('q-check', 'grow_together', false, 90, 'checkup', null, '{}', true, 'Q Check', 'd', 'h');
create function tests.sp(p_deck text, p_key text, p_n int, p_kind text, p_body jsonb) returns void language sql as $$
  select private.seed_game_prompt(p_deck, p_key, p_n, p_kind, 1, 'support', null, 'warm', 'preference', 'normal', true, '{}', true, null, true,
    p_body, md5(p_key || p_body::text))
$$;
select tests.sp('q-wish', 'w' || n, n, 'consent', jsonb_build_object('self', 'Wish ' || n, 'icon', 'heart')) from generate_series(1, 5) n;
select tests.sp('q-check', 'a' || n, n, 'area_rating', jsonb_build_object('self', 'Area ' || n, 'icon', 'heart')) from generate_series(1, 4) n;
create function tests.pid(p_round uuid, p_key text) returns uuid language sql security definer as $$
  select rp.id from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = p_round and p.key = p_key
$$;
grant execute on all functions in schema tests to authenticated;

-- M1: a wish both said yes to, one only Ada wants -----------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.start_round('q-wish') as w \gset
select public.answer(tests.pid(:'w', 'w' || n), 'self', '{"consent": "yes"}') from generate_series(1, 2) n;
select public.answer(tests.pid(:'w', 'w' || n), 'self', '{"consent": "maybe"}') from generate_series(3, 5) n;
select public.finish_turn(:'w');
select tests.authenticate_as(:'b');
select public.answer(tests.pid(:'w', 'w1'), 'self', '{"consent": "yes"}');
select public.answer(tests.pid(:'w', 'w' || n), 'self', '{"consent": "no"}') from generate_series(2, 5) n;
select public.finish_turn(:'w');

select lives_ok(format($$select public.react(%L, 'love')$$, tests.pid(:'w', 'w1')), 'M1: a shared wish takes a reaction');
select lives_ok(format($$select public.post_thread_message('game', %L, 'yes!')$$, tests.pid(:'w', 'w1')), 'M1: and a message');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.react(%L, 'love')$$, tests.pid(:'w', 'w2')), 'P0001', 'FLOVE:NOT_FOUND', 'M1: none on a wish only one said yes to');
select throws_ok(format($$select public.post_thread_message('game', %L, 'hm')$$, tests.pid(:'w', 'w2')), 'P0001', 'FLOVE:NOT_FOUND', 'M1: and no message');
select throws_ok(format($$select public.react(%L, 'love')$$, tests.pid(:'w', 'w3')), 'P0001', 'FLOVE:NOT_FOUND', 'M1: nor on one nobody said yes to');
select public.delete_my_answer(tests.pid(:'w', 'w1'));
select lives_ok(format($$select public.react(%L, null)$$, tests.pid(:'w', 'w1')), 'M1: taking a reaction back stays possible');

-- L3 and M1 on the check-up: Ben rates one area low and leaves the rest ------------------------------------------------
select public.start_round('q-check') as g \gset
select public.answer(tests.pid(:'g', 'a' || n), 'self', jsonb_build_object('n', case when n <= 3 then 4 else 1 end)) from generate_series(1, 4) n;
select public.set_growth(:'g', 'a1', 'a walk');
select public.finish_turn(:'g');
select tests.authenticate_as(:'b');
select public.answer(tests.pid(:'g', 'a1'), 'self', '{"n": 4}');
select public.pass_prompt(tests.pid(:'g', 'a' || n)) from generate_series(2, 4) n;
select public.set_growth(:'g', 'a1', 'a walk');
select public.finish_turn(:'g');
select is((select (summary ->> 'gentle')::boolean from public.game_results where round_id = :'g'), true, 'L3: rated low on the one area rated is mostly low');
select throws_ok(format($$select public.react(%L, 'love')$$, tests.pid(:'g', 'a1')), 'P0001', 'FLOVE:NOT_FOUND', 'M1: a rating card takes no reaction');
select throws_ok(format($$select public.post_thread_message('game', %L, 'hm')$$, tests.pid(:'g', 'a4')), 'P0001', 'FLOVE:NOT_FOUND', 'M1: and no message');
select public.delete_my_answer(tests.pid(:'g', 'a1'));
select is((select (summary ->> 'gentle')::boolean from public.game_results where round_id = :'g'), false, 'L3: with nothing rated there is no gentle note');

-- M5: the month begins at midnight --------------------------------------------------------------------------------------
reset role;
update public.game_rounds set created_at = '2027-01-10 12:00+01' where id = :'g';
create function tests.free_at(p_couple uuid, p_at timestamptz) returns date language sql as $$
  select private.game_checkup_free_from_at(d, p_couple, p_at) from public.game_decks d where d.key = 'q-check'
$$;
select is(tests.free_at(:'cpl', '2027-01-31 23:30+01'), '2027-02-01'::date, 'M5: still January');
select is(tests.free_at(:'cpl', '2027-02-01 01:00+01'), null, 'M5: at 01:00 on 1 February January''s check-up no longer blocks');
update public.game_rounds set created_at = '2027-02-01 01:00+01' where id = :'g';
select is(tests.free_at(:'cpl', '2027-02-01 12:00+01'), '2027-03-01'::date, 'M5: one started at 01:00 counts for February');
select is(tests.free_at(:'cpl', '2027-01-31 12:00+01'), null, 'M5: and not for January');
select is((select count(*)::int from public.game_reactions), 1, 'M1: only the reaction of the shared wish was ever stored');
-- L4: a later check-up's experiment ---------------------------------------------------------------------------------------
reset role;
update public.game_rounds set created_at = now() - interval '40 days', completed_at = now() - interval '40 days' where id = :'g';
select tests.authenticate_as(:'a');
select is((public.get_round(:'w') ->> 'newer_experiment')::boolean, false, 'L4: no experiment, nothing newer');
reset role;
insert into public.game_experiments (couple_id, round_id, area, from_user_id, title, starts_on, ends_on)
select :'cpl', :'w', 'support', :'a', 'a walk', private.couple_day_at(:'cpl', now()), private.couple_day_at(:'cpl', now()) + 6;
update public.game_rounds set status = 'complete', completed_at = now() - interval '40 days' where id = :'g';
select tests.authenticate_as(:'a');
select is((public.get_round(:'g') ->> 'newer_experiment')::boolean, true, 'L4: the old check-up knows of the newer week');
select * from finish();
rollback;

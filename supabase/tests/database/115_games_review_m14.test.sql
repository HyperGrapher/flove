-- Review M14 2026-12-22: results follow answers removed by cascade (M4), a used-up Deep Talk rung (L1), "new" counts
-- only what can be drawn (L3), a nudge only after my own turn (L5), and another couple's realtime channel (L9).
begin;
select plan(16);

select tests.create_user('r14-a@example.test', 'Ada') as a \gset
select tests.create_user('r14-b@example.test', 'Ben') as b \gset
select tests.create_user('r14-c@example.test', 'Cem') as c \gset
select tests.create_user('r14-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset
select tests.make_couple(:'c', :'d', 'Europe/Berlin') as other \gset

select private.seed_game_deck('r-know', 'know_me', false, 90, 'standard', null, '{}', true, 'R Know', 'd', 'h1');
select private.seed_game_deck('r-pair', 'this_or_that', false, 90, 'standard', null, '{}', true, 'R Pair', 'd', 'h1');
select private.seed_game_deck('r-deep', 'deep_talk', false, 90, 'standard', null, '{}', true, 'R Deep', 'd', 'h1');

create function tests.seed14(p_deck text, p_key text, p_n int, p_kind text, p_depth int, p_body jsonb) returns void
language sql as $$
  select private.seed_game_prompt(p_deck, p_key, p_n, p_kind, p_depth, 'love_map', null, 'playful', 'preference', 'normal', true,
    '{}', true, null, true, p_body, md5(p_key || p_body::text))
$$;
select tests.seed14('r-know', 'rk' || n, n, 'choice', 1,
  '{"self": "S", "guess": "G", "options": [{"key": "x", "label": "X"}, {"key": "y", "label": "Y"}]}') from generate_series(1, 8) n;
select tests.seed14('r-pair', 'rp' || n, n, 'choice', 1,
  '{"self": "Mode:", "options": [{"key": "x", "label": "X"}, {"key": "y", "label": "Y"}]}') from generate_series(1, 12) n;
-- two lightest prompts only, six on each of the other rungs
select tests.seed14('r-deep', 'rd' || n, n, 'text', case when n <= 2 then 1 when n <= 8 then 2 else 3 end, '{"self": "Tell me"}')
from generate_series(1, 14) n;

create function tests.play14(p_round uuid, p_option text) returns void
language plpgsql as $$
declare c jsonb; r text;
begin
  for c in select * from jsonb_array_elements(public.get_round(p_round) -> 'prompts') loop
    foreach r in array case when public.get_round(p_round) ->> 'type' = 'know_me' then array['self', 'guess'] else array['self'] end loop
      perform public.answer((c ->> 'id')::uuid, r, jsonb_build_object('option', p_option));
    end loop;
  end loop;
end $$;
grant execute on all functions in schema tests to authenticated;

-- L5: a nudge only once my turn is handed over ------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.start_round('r-know') as kr \gset
select is(public.get_round(:'kr') ->> 'can_nudge', 'false', 'no nudge offered while it is my turn');
select throws_ok(format($$select public.nudge_round(%L)$$, :'kr'), 'P0001', 'FLOVE:INVALID:turn', 'and none accepted');
select tests.play14(:'kr', 'x'); select public.finish_turn(:'kr');
select is(public.get_round(:'kr') ->> 'can_nudge', 'true', 'offered once I finished');
select lives_ok(format($$select public.nudge_round(%L)$$, :'kr'), 'and accepted');

-- M4: the snapshot forgets answers that are removed by cascade --------------------------------------------------------
select tests.authenticate_as(:'b');
select tests.play14(:'kr', 'y'); select public.finish_turn(:'kr');
select public.start_round('r-pair') as pr \gset
select tests.play14(:'pr', 'x'); select public.finish_turn(:'pr');
select tests.authenticate_as(:'a');
select tests.play14(:'pr', 'x'); select public.finish_turn(:'pr');
reset role;
select ok((select jsonb_array_length(summary -> 'learned') > 0 from public.game_results where round_id = :'kr'), 'there are things learned');
select is((select (summary ->> 'count')::int from public.game_results where round_id = :'pr'), 12, 'and twelve same picks');
delete from public.profiles where id = :'b';
select is((select jsonb_array_length(summary -> 'learned') from public.game_results where round_id = :'kr'), 0, 'their values leave the snapshot');
select is((select (summary ->> 'total')::int from public.game_results where round_id = :'kr'), 0, 'and the Know Me total drops');
select is((select (summary ->> 'count')::int from public.game_results where round_id = :'pr'), 0, 'nobody is compared with themself');
select is((select jsonb_array_length(summary -> 'items') from public.game_results where round_id = :'pr'), 0, 'no card keeps a verdict');

-- L1: a used-up rung gives its oldest prompts again, the split stays even ----------------------------------------------
insert into public.game_seen (couple_id, prompt_id, seen_at)
select :'other', p.id, now() - interval '3 days' from public.game_prompts p where p.key in ('rd1', 'rd2');
select tests.authenticate_as(:'c'); select public.set_game_comfort(3);
select tests.authenticate_as(:'d'); select public.set_game_comfort(3);
select public.start_round('r-deep') as dr \gset
reset role;
select is((select array_agg(p.depth::int order by rp.position) from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id where rp.round_id = :'dr'),
  array[1, 1, 2, 2, 3, 3], 'still two on each rung');

-- L3: only prompts that can be drawn count as new ----------------------------------------------------------------------
select tests.seed14('r-deep', 'rd_new', 15, 'text', 3, '{"self": "Tell me"}');
update public.game_prompts set created_at = now() + interval '1 minute' where key = 'rd_new';
update public.game_prefs set comfort = 2 where user_id in (:'c', :'d');
select tests.authenticate_as(:'c');
select is((select (x ->> 'new_since_last')::int from jsonb_array_elements(public.explore_state() -> 'decks') x where x ->> 'key' = 'r-deep'), 0, 'above the shared level: not new');
select public.set_game_comfort(3);
select tests.authenticate_as(:'d'); select public.set_game_comfort(3);
select is((select (x ->> 'new_since_last')::int from jsonb_array_elements(public.explore_state() -> 'decks') x where x ->> 'key' = 'r-deep'), 1, 'within it: new');

-- L9: another couple's channel cannot be read or written ---------------------------------------------------------------
reset role;
insert into realtime.messages (topic, extension, event, private) values ('games:' || :'other', 'broadcast', 'flip', true);
select tests.authenticate_as(:'c');
select set_config('realtime.topic', 'games:' || :'other', true);
select is((select count(*)::int from realtime.messages where topic = 'games:' || :'other'), 1, 'a couple reads its own channel');
select tests.authenticate_as(:'a');
select set_config('realtime.topic', 'games:' || :'other', true);
select is((select count(*)::int from realtime.messages where topic = 'games:' || :'other'), 0, 'another couple reads nothing');
select throws_ok($$insert into realtime.messages (topic, extension, event, private) values (current_setting('realtime.topic'), 'broadcast', 'flip', true)$$, '42501', null, 'and cannot write');

select * from finish();
rollback;

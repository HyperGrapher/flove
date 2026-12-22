-- M14: the Test partner bot plays rounds (docs/plan/M14-explore-games.md, docs/plan/M04a-solo-testing.md). Dev only:
-- every entry point is behind `private.require_tester`. The dispatch keeps its branches in a base function from here on,
-- so a milestone adds its own in front of it instead of copying all of them.

alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_base;
alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_base;

-- Answers up to `p_cards` cards of a round as the bot (runs signed in as the bot). Every value is fixed by the card's
-- position, so a tester sees each outcome: matches, "so close", new things, tiny debates, "you both said ME" and, in a
-- round of eight or more, one passed card.
create function private.dev_play_round(p_caller uuid, p_bot uuid, p_round uuid, p_cards int) returns int
language plpgsql set search_path = ''
as $$
declare
  v_type text := (select r.type_key from public.game_rounds r where r.id = p_round);
  v_size int := (select r.size from public.game_rounds r where r.id = p_round);
  v_card record;
  v_keys text[];
  v_theirs jsonb;
  v_done int := 0;
begin
  for v_card in
    select rp.id, rp.position, v.kind, v.body
    from public.game_round_prompts rp join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    where rp.round_id = p_round and not private.game_prompt_done(rp.id, p_bot)
    order by rp.position limit p_cards
  loop
    v_done := v_done + 1;
    if v_size >= 8 and v_card.position = 6 then
      perform public.pass_prompt(v_card.id);
      continue;
    end if;
    select a.value into v_theirs from public.game_answers a
    where a.round_prompt_id = v_card.id and a.user_id = p_caller and a.role = 'self';
    if v_card.kind = 'choice' then
      select array_agg(o ->> 'key' order by n) into v_keys from jsonb_array_elements(v_card.body -> 'options') with ordinality as x(o, n);
      perform public.answer(v_card.id, 'self', case when v_type = 'this_or_that' and v_theirs is not null and v_card.position % 3 <> 0
        then v_theirs else jsonb_build_object('option', v_keys[1 + v_card.position % cardinality(v_keys)]) end);
      if v_type = 'know_me' then
        perform public.answer(v_card.id, 'guess', case when v_theirs is not null and v_card.position % 2 = 1
          then v_theirs else jsonb_build_object('option', v_keys[1]) end);
      end if;
    elsif v_card.kind = 'scale' then
      perform public.answer(v_card.id, 'self', jsonb_build_object('n', 4));
      if v_type = 'know_me' then
        perform public.answer(v_card.id, 'guess', jsonb_build_object('n', 3));
      end if;
    elsif v_card.kind = 'who' then
      perform public.answer(v_card.id, 'self', case
        when v_card.position % 4 = 1 then '{"who": "me"}'::jsonb
        when v_theirs ->> 'who' = 'me' then '{"who": "partner"}'
        when v_theirs ->> 'who' = 'partner' then '{"who": "me"}'
        else '{"who": "both"}' end);
    elsif v_card.kind = 'text' then
      perform public.answer(v_card.id, 'self', jsonb_build_object('text', 'Test partner answer ' || v_card.position));
    end if;
  end loop;
  if private.game_done_count(p_round, p_bot) = v_size then
    perform public.finish_turn(p_round);
  end if;
  return v_done;
end
$$;

create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_row record;
  v_done int := 0;
  v_round uuid;
begin
  case p_action
    -- The bot plays its turn in every open round it has not finished. Args: round_id (only that round), cards (only the
    -- next n cards, for Deep Talk and live rounds, which open card by card).
    when 'play_round' then
      for v_row in
        select r.id from public.game_rounds r join public.game_round_players p on p.round_id = r.id and p.user_id = p_bot
        where r.couple_id = private.my_couple_id() and r.status = 'active' and p.finished_at is null
          and (p_args ->> 'round_id' is null or r.id = (p_args ->> 'round_id')::uuid)
        order by r.created_at
      loop
        perform private.dev_play_round(p_caller, p_bot, v_row.id, coalesce((p_args ->> 'cards')::int, 100));
        v_done := v_done + 1;
      end loop;
      return jsonb_build_object('action', 'play_round', 'result', case when v_done = 0 then 'nothing_pending' else 'ok' end,
                                'count', v_done);

    -- The bot starts a round (args: deck, default little-things) and plays its turn, so mine is next. `play: false`
    -- only starts it.
    when 'start_round' then
      v_round := public.start_round(coalesce(p_args ->> 'deck', 'little-things'), 'async');
      if coalesce((p_args ->> 'play')::boolean, true) then
        perform private.dev_play_round(p_caller, p_bot, v_round, 100);
      end if;
      return jsonb_build_object('action', 'start_round', 'result', 'ok', 'round_id', v_round);

    else
      return private.dev_run_action_base(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language plpgsql set search_path = ''
as $$
declare
  v_actions text[] := private.dev_pending_actions_base(p_caller, p_bot);
begin
  if exists (
    select 1 from public.game_rounds r join public.game_round_players p on p.round_id = r.id and p.user_id = p_bot
    where r.couple_id = private.my_couple_id() and r.status = 'active' and p.finished_at is null
  ) then
    v_actions := array_append(v_actions, 'play_round');
  end if;
  return v_actions;
end
$$;

revoke execute on function private.dev_play_round(uuid, uuid, uuid, int), private.dev_run_action(uuid, uuid, text, jsonb),
  private.dev_pending_actions(uuid, uuid) from public, anon, authenticated;

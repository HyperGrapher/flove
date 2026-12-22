-- M15: the Test partner bot plays Same Page, Wish List and Grow Together (docs/plan/M04a-solo-testing.md). Dev only, as
-- before. New in this version of the function: ranks, wishes, ratings, the check-up's own wish and the pause word. Where I
-- have played first, two of three Same Page sliders match mine and every third is far away.
create or replace function private.dev_play_round(p_caller uuid, p_bot uuid, p_round uuid, p_cards int) returns int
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
    select rp.id, rp.position, v.kind, v.body, p.special
    from public.game_round_prompts rp join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    join public.game_prompts p on p.id = rp.prompt_id
    where rp.round_id = p_round and not private.game_prompt_done(rp.id, p_bot)
    order by rp.position limit p_cards
  loop
    v_done := v_done + 1;
    if v_size >= 8 and v_card.position = 6 and v_type not in ('wish_list', 'grow_together') then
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
      perform public.answer(v_card.id, 'self', jsonb_build_object('n', case
        when v_type <> 'same_page' or v_theirs is null then 4
        when v_card.position % 3 <> 0 then (v_theirs ->> 'n')::int
        when (v_theirs ->> 'n')::int > 3 then 1 else 5 end));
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
      perform public.answer(v_card.id, 'self', jsonb_build_object('text', case when v_card.special = 'pause_word' then 'Pineapple'
        else 'Test partner answer ' || v_card.position end));
    elsif v_card.kind = 'rank' then
      select array_agg(o ->> 'key' order by n) into v_keys from jsonb_array_elements(v_card.body -> 'options') with ordinality as x(o, n);
      perform public.answer(v_card.id, 'self', jsonb_build_object('top', case
        when v_card.position % 2 = 0 then to_jsonb(v_keys[1:3]) else to_jsonb(v_keys[cardinality(v_keys) - 2:]) end));
    elsif v_card.kind = 'consent' then
      perform public.answer(v_card.id, 'self', jsonb_build_object('consent', (array['yes', 'yes', 'maybe', 'no'])[1 + v_card.position % 4]));
    elsif v_card.kind = 'area_rating' then
      perform public.answer(v_card.id, 'self', jsonb_build_object('n', 1 + v_card.position % 4));
    end if;
  end loop;
  if private.game_done_count(p_round, p_bot) = v_size then
    if (select d.flow from public.game_rounds r join public.game_decks d on d.id = r.deck_id where r.id = p_round) = 'checkup' then
      -- the first area, which the bot rated "Good"
      perform public.set_growth(p_round, (
        select p.key from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id
        where rp.round_id = p_round order by rp.position limit 1), 'had one slow breakfast together every weekend');
    end if;
    perform public.finish_turn(p_round);
  end if;
  return v_done;
end
$$;

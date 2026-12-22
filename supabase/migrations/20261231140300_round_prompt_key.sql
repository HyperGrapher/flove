-- M15: get_round names each card's prompt (`key`): the check-up stores the area to grow by it (set_growth). Nothing else changed.
create or replace function public.get_round(round_id uuid) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_round public.game_rounds;
  v_deck public.game_decks;
begin
  select r.* into v_round from public.game_rounds r where r.id = get_round.round_id and r.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_round.status = 'complete' and not exists (select 1 from private.game_history_open(v_couple) h where h.id = v_round.id) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  select d.* into v_deck from public.game_decks d where d.id = v_round.deck_id;
  return private.game_history_json(v_round, v_me) || jsonb_build_object(
    'deck_info', private.game_deck_json(v_deck, v_couple, private.game_shared_comfort(v_couple)),
    'growth', private.game_growth_json(v_round, v_me),
    'experiment', private.game_experiment_json(v_couple, v_round.id),
    'pause_word', (select c.pause_word from public.game_couple_prefs c where c.couple_id = v_couple),
    'area_sync', case when v_round.type_key = 'know_me' then (
      select coalesce(jsonb_object_agg(x.area, jsonb_build_object('same', x.same, 'total', x.total)), '{}') from (
        select a.key as area, sum((a.value ->> 'same')::int) as same, sum((a.value ->> 'total')::int) as total
        from public.game_rounds r join public.game_results g on g.round_id = r.id
        cross join lateral jsonb_each(g.summary -> 'areas') a
        where r.couple_id = v_couple and r.status = 'complete' and r.type_key = 'know_me'
        group by a.key) x) end,
    'prompts', (
      select coalesce(jsonb_agg(jsonb_build_object(
        'id', rp.id, 'key', p.key, 'position', rp.position, 'kind', v.kind, 'depth', v.depth, 'area', v.area, 'special', p.special,
        'body', v.body, 'open', private.game_prompt_open(rp.id),
        'partner_done', (select private.game_prompt_done(rp.id, pl.user_id) from public.game_round_players pl
                         where pl.round_id = v_round.id and pl.user_id <> v_me),
        'mine', (select coalesce(jsonb_object_agg(a.role, jsonb_build_object('value', a.value, 'passed', a.passed,
                   'deleted', a.deleted_at is not null, 'private', a.private_insights)), '{}')
                 from public.game_answers a where a.round_prompt_id = rp.id and a.user_id = v_me),
        'theirs', (select coalesce(jsonb_object_agg(a.role, jsonb_build_object('value', a.value, 'passed', a.passed,
                   'deleted', a.deleted_at is not null)), '{}')
                 from public.game_answers a where a.round_prompt_id = rp.id and a.user_id <> v_me
                   and private.game_answer_visible(rp.id, a.user_id)),
        'my_reaction', (select x.reaction from public.game_reactions x where x.round_prompt_id = rp.id and x.user_id = v_me),
        'partner_reaction', (select x.reaction from public.game_reactions x where x.round_prompt_id = rp.id and x.user_id <> v_me),
        'messages', (select count(*) from public.thread_messages m where m.subject_type = 'game' and m.subject_id = rp.id)
      ) order by rp.position), '[]')
      from public.game_round_prompts rp
      join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
      join public.game_prompts p on p.id = rp.prompt_id
      where rp.round_id = v_round.id));
end
$$;

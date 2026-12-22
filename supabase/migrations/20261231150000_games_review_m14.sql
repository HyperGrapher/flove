-- Review M14 2026-12-22 (docs/reviews/review-M14-2026-12-22.md): M4, L1, L3 and L5.

-- M4: the results are a snapshot, so answers that disappear by cascade (account deletion) must leave it too. A round with
-- one player left compares nobody: its numbers and lists are emptied.
create or replace function private.store_game_results(p_round uuid) returns void
language sql security definer set search_path = ''
as $$
  insert into public.game_results (round_id, summary, rules_version, computed_at)
  select p_round,
    case when (select count(*) from public.game_round_players p where p.round_id = p_round) >= 2 then r.summary
    else (select jsonb_object_agg(e.key, case jsonb_typeof(e.value)
            when 'number' then to_jsonb(0) when 'array' then '[]'::jsonb when 'object' then '{}'::jsonb
            when 'boolean' then to_jsonb(false) else 'null'::jsonb end)
          from jsonb_each(r.summary) e) end,
    1, now()
  from (select private.game_results(p_round) as summary) r
  on conflict (round_id) do update set summary = excluded.summary, rules_version = excluded.rules_version, computed_at = now()
$$;

create function private.recompute_after_answers_removed() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.store_game_results(x.id)
  from (
    select distinct r.id
    from removed a
    join public.game_round_prompts rp on rp.id = a.round_prompt_id
    join public.game_rounds r on r.id = rp.round_id
    where r.status = 'complete'
  ) x;
  return null;
end
$$;

create trigger game_answers_removed
after delete on public.game_answers
referencing old table as removed
for each statement execute function private.recompute_after_answers_removed();

-- L1
create or replace function private.draw_round_mixed(p_round uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds;
  v_stages text[];
  v_picked uuid[] := '{}';
  v_areas text[] := '{}';
  v_heavy int := 0;
  v_light boolean;
  v_rungs int[];
  v_rung int;
  v_quota int;
  v_pick record;
  v_n int;
begin
  select * into v_round from public.game_rounds r where r.id = p_round;
  v_stages := private.game_couple_stages(v_round.couple_id);
  v_light := v_round.type_key in ('know_me', 'this_or_that', 'most_likely');

  -- Deep Talk first fills every rung with an even share: fresh prompts, then that rung's least recently seen ones (review
  -- M14 L1). Whatever is still missing comes from the general rule below. The other types have no rungs.
  if v_round.type_key = 'deep_talk' then
    select array_agg(distinct p.depth::int order by p.depth::int) into v_rungs
    from public.game_prompts p
    where p.deck_id = v_round.deck_id and private.game_eligible(v_round.type_key, p, v_round.depth_cap);
    v_quota := v_round.size / cardinality(v_rungs);
  else
    v_rungs := '{}';
  end if;

  foreach v_rung in array v_rungs || 0 loop
    v_n := 0;
    while cardinality(v_picked) < v_round.size and (v_rung = 0 or v_n < v_quota) loop
      select p.id, p.area, p.tone into v_pick
      from public.game_prompts p
      left join public.game_seen s on s.couple_id = v_round.couple_id and s.prompt_id = p.id
      where p.deck_id = v_round.deck_id and private.game_eligible(v_round.type_key, p, v_round.depth_cap)
        and p.id <> all (v_picked)
        and (v_rung = 0 or p.depth = v_rung)
      order by
        s.seen_at nulls first,                                                      -- fresh first, then the oldest
        (cardinality(p.stage_tags) > 0 and not (p.stage_tags && v_stages)),         -- prompts for another stage last
        (v_light and p.tone in ('reflective', 'growth') and v_heavy >= v_round.size / 2),
        (select count(*) from unnest(v_areas) a where a = p.area),                  -- spread the areas
        random()
      limit 1;
      exit when not found;
      v_picked := v_picked || v_pick.id;
      v_areas := v_areas || v_pick.area;
      v_n := v_n + 1;
      if v_pick.tone in ('reflective', 'growth') then
        v_heavy := v_heavy + 1;
      end if;
    end loop;
  end loop;

  insert into public.game_round_prompts (round_id, position, prompt_id, rev, seen_before)
  select v_round.id,
         row_number() over (order by case when v_round.type_key = 'deep_talk' then p.depth else 0 end, o.n),
         p.id, p.rev, s.seen_at
  from unnest(v_picked) with ordinality as o(id, n)
  join public.game_prompts p on p.id = o.id
  left join public.game_seen s on s.couple_id = v_round.couple_id and s.prompt_id = p.id;

  insert into public.game_seen (couple_id, prompt_id, round_id, seen_at)
  select v_round.couple_id, rp.prompt_id, v_round.id, now() from public.game_round_prompts rp where rp.round_id = v_round.id
  on conflict (couple_id, prompt_id) do update set round_id = excluded.round_id, seen_at = excluded.seen_at;
end
$$;

-- L3: only prompts that can be drawn count as new.
create or replace function private.game_deck_json(d public.game_decks, p_couple uuid, p_cap int) returns jsonb
language sql stable security definer set search_path = ''
as $$
  with last_round as (
    select max(r.created_at) as at from public.game_rounds r where r.couple_id = p_couple and r.deck_id = d.id
  ), p as (
    select gp.depth, gp.created_at, gp.kind, s.prompt_id is not null and d.flow <> 'checkup' as seen,
           private.game_prompt_fits(d, gp, p_couple, p_cap) as eligible
    from public.game_prompts gp
    left join public.game_seen s on s.couple_id = p_couple and s.prompt_id = gp.id
    where gp.deck_id = d.id and gp.active
  )
  select jsonb_build_object(
    'key', d.key, 'type', d.type_key, 'title', d.title, 'description', d.description, 'premium', d.premium, 'sort', d.sort,
    'art', d.art_key, 'flow', d.flow,
    'opens_at', private.game_opens_at(d, p_couple), 'free_from', private.game_checkup_free_from(d, p_couple),
    'total', count(*), 'seen', count(*) filter (where p.seen),
    'eligible', count(*) filter (where p.eligible),
    'fresh', count(*) filter (where p.eligible and not p.seen),
    'new_since_last', count(*) filter (where p.eligible and p.created_at > (select at from last_round)),
    'min_depth', coalesce(min(p.depth), 1), 'max_depth', coalesce(max(p.depth), 1),
    'last_played_at', (select at from last_round),
    'open_round', (select r.id from public.game_rounds r where r.couple_id = p_couple and r.deck_id = d.id and r.status = 'active'))
  from p
$$;

-- L5: a nudge only once my own turn is handed over.
create or replace function private.game_round_json(r public.game_rounds, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'id', r.id, 'type', r.type_key, 'deck', d.key, 'title', d.title, 'art', d.art_key, 'flow', d.flow, 'mode', r.mode, 'status', r.status,
    'depth_cap', r.depth_cap, 'size', r.size, 'started_by', r.started_by, 'created_at', r.created_at,
    'completed_at', r.completed_at,
    'my_done', private.game_done_count(r.id, p_me), 'partner_done', private.game_done_count(r.id, them.user_id),
    'my_finished_at', me.finished_at, 'partner_finished_at', them.finished_at, 'my_revealed_at', me.revealed_at,
    'nudged_at', me.last_nudged_at,
    'can_nudge', r.status = 'active' and me.finished_at is not null and them.finished_at is null and (me.last_nudged_at is null
      or private.couple_day_at(r.couple_id, me.last_nudged_at) < private.couple_day_at(r.couple_id, now())),
    'opened', case when r.status = 'active' and (r.mode = 'live' or r.type_key = 'deep_talk') then (
      select count(*) from public.game_round_prompts rp where rp.round_id = r.id and private.game_prompt_open(rp.id)) else 0 end)
  from public.game_decks d
  left join public.game_round_players me on me.round_id = r.id and me.user_id = p_me
  left join public.game_round_players them on them.round_id = r.id and them.user_id <> p_me
  where d.id = r.deck_id
$$;

create or replace function public.nudge_round(round_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
  v_me uuid := auth.uid();
begin
  if v_round.status <> 'active'
     or exists (select 1 from public.game_round_players p where p.round_id = v_round.id and p.user_id <> v_me and p.finished_at is not null)
     -- it is my turn, not theirs (review M14 L5)
     or exists (select 1 from public.game_round_players p where p.round_id = v_round.id and p.user_id = v_me and p.finished_at is null) then
    raise exception 'FLOVE:INVALID:turn';
  end if;
  if exists (
    select 1 from public.game_round_players p
    where p.round_id = v_round.id and p.user_id = v_me and p.last_nudged_at is not null
      and private.couple_day_at(v_round.couple_id, p.last_nudged_at) = private.couple_day_at(v_round.couple_id, now())
  ) then
    raise exception 'FLOVE:LIMIT:nudge';
  end if;
  update public.game_round_players p set last_nudged_at = now() where p.round_id = v_round.id and p.user_id = v_me;
  perform private.emit(v_round.couple_id, v_me, 'game_nudge', 'game', v_round.id, private.game_payload(v_round.id));
end
$$;

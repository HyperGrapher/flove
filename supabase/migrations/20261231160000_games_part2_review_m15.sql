-- Review of M15 (docs/reviews/review-M15-2026-12-22.md): M1, M5, L3.

-- M1: wishes and ratings are private unless shared (D-225), in SQL and not only in the app: nobody reacts to, or talks
-- under, a rating card, or a wish card that not both said yes to. A reaction would tell the partner that I wanted it.
create function private.game_prompt_shared(p_round_prompt uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1
    from public.game_round_prompts rp
    join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    where rp.id = p_round_prompt
      and (v.kind not in ('consent', 'area_rating')
        or (v.kind = 'consent'
          and (select count(*) from public.game_answers a
               where a.round_prompt_id = rp.id and a.role = 'self' and a.value ->> 'consent' = 'yes') = 2))
  )
$$;
revoke all on function private.game_prompt_shared(uuid) from public;

create or replace function public.react(round_prompt_id uuid, reaction text default null) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_round uuid;
begin
  if not private.my_game_prompt(react.round_prompt_id) or not private.game_prompt_open(react.round_prompt_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- a new reaction only on a card both may know about; taking my own back stays possible (M1)
  if react.reaction is not null and not private.game_prompt_shared(react.round_prompt_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  select rp.round_id into v_round from public.game_round_prompts rp where rp.id = react.round_prompt_id;
  if react.reaction is null then
    delete from public.game_reactions x where x.round_prompt_id = react.round_prompt_id and x.user_id = v_me;
    perform private.emit(v_couple, v_me, 'game_changed', 'game', v_round, private.game_payload(v_round), true);
    return;
  end if;
  if react.reaction not in ('love', 'laugh', 'wow', 'proud') then
    raise exception 'FLOVE:INVALID:reaction';
  end if;
  insert into public.game_reactions as x (round_prompt_id, user_id, reaction)
  values (react.round_prompt_id, v_me, react.reaction)
  on conflict on constraint game_reactions_pkey do update set reaction = excluded.reaction, created_at = now();
  -- one feed row per round and half hour; further reactions only refresh the partner's phone
  perform private.emit(v_couple, v_me, 'game_reaction', 'game', v_round, private.game_payload(v_round), exists (
    select 1 from public.feed_events e where e.couple_id = v_couple and e.actor_id = v_me and e.type = 'game_reaction'
      and e.subject_id = v_round and not e.silent and e.created_at > now() - interval '30 minutes'));
end
$$;

create or replace function private.can_read_thread(p_type text, p_subject uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select case p_type
    when 'question' then exists (
      select 1
      from public.daily_set_items i
      join public.daily_sets s on s.id = i.set_id
      where i.id = p_subject
        and s.couple_id = private.my_couple_id()
        and private.has_answered(i.set_id, i.question_id)
    )
    when 'letter' then exists (
      select 1
      from public.letters l
      where l.id = p_subject
        and l.couple_id = private.my_couple_id()
        and l.status in ('delivered', 'opened')
    )
    when 'game' then private.my_game_prompt(p_subject) and private.game_prompt_open(p_subject)
      and private.game_prompt_shared(p_subject)
    else false
  end
$$;

-- M5: the free check-up's month is the calendar month in the couple's zone. The day start (03:00) does not move it.
-- The time is a parameter so that the first hours of a month can be tested.
create function private.game_checkup_free_from_at(d public.game_decks, p_couple uuid, at_time timestamptz) returns date
language sql stable security definer set search_path = ''
as $$
  select (date_trunc('month', at_time at time zone c.timezone) + interval '1 month')::date
  from public.couples c
  where c.id = p_couple and d.flow = 'checkup' and not public.is_premium(p_couple) and exists (
    select 1 from public.game_rounds r join public.game_decks x on x.id = r.deck_id and x.flow = 'checkup'
    where r.couple_id = p_couple and r.status <> 'ended'
      and date_trunc('month', r.created_at at time zone c.timezone) = date_trunc('month', at_time at time zone c.timezone))
$$;
revoke all on function private.game_checkup_free_from_at(public.game_decks, uuid, timestamptz) from public;

create or replace function private.game_checkup_free_from(d public.game_decks, p_couple uuid) returns date
language sql stable security definer set search_path = ''
as $$
  select private.game_checkup_free_from_at(d, p_couple, now())
$$;

-- L3: the gentle note measures rated areas only.
create or replace function private.game_results(p_round uuid) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_round public.game_rounds;
  v_flow text;
  v_out jsonb;
begin
  select * into v_round from public.game_rounds r where r.id = p_round;
  if v_round.type_key not in ('same_page', 'wish_list', 'grow_together') then
    return private.game_results_pairs(p_round);
  end if;
  select d.flow into v_flow from public.game_decks d where d.id = v_round.deck_id;

  with players as (
    select min(p.user_id::text)::uuid as a, max(p.user_id::text)::uuid as b from public.game_round_players p where p.round_id = p_round
  ), pair as (
    select rp.id, rp.position, v.kind, a.value as a, b.value as b
    from public.game_round_prompts rp
    join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    cross join players
    left join public.game_answers a on a.round_prompt_id = rp.id and a.role = 'self' and a.user_id = players.a
    left join public.game_answers b on b.round_prompt_id = rp.id and b.role = 'self' and b.user_id = players.b
    where rp.round_id = p_round
  ), measured as (
    select pair.*,
      case when pair.kind = 'scale' then abs((pair.a ->> 'n')::int - (pair.b ->> 'n')::int) end as steps,
      case when pair.kind = 'rank' then (select count(*)::int from jsonb_array_elements_text(pair.a -> 'top') x
                                         where (pair.b -> 'top') ? x) end as shared
    from pair
  ), judged as (
    select m.*, case
        when m.a is null or m.b is null then null
        when m.kind = 'scale' then case when m.steps <= 1 then 'aligned' else 'chat' end
        when m.kind = 'rank' then case when m.shared >= 2 then 'aligned' else 'chat' end
        when m.kind = 'choice' then case when m.a = m.b then 'aligned' else 'chat' end
        when m.kind = 'text' then 'both'
      end as verdict
    from measured m
  )
  select case
    when v_round.type_key = 'wish_list' then (
      select jsonb_build_object('count', count(*), 'total', v_round.size,
        'items', coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'verdict', 'both') order by p.position), '[]'))
      from pair p where p.a ->> 'consent' = 'yes' and p.b ->> 'consent' = 'yes')
    when v_flow = 'checkup' then (
      select jsonb_build_object(
        'count', count(*) filter (where (p.a ->> 'n')::int <= 2 and (p.b ->> 'n')::int <= 2), 'total', v_round.size,
        'items', coalesce(jsonb_agg(jsonb_build_object('id', p.id, 'verdict', 'strength') order by p.position)
          filter (where (p.a ->> 'n')::int <= 2 and (p.b ->> 'n')::int <= 2), '[]'),
        'match', (select count(distinct g.focus_area) = 1 and count(*) = 2 from public.game_growth g where g.round_id = p_round),
        -- only rated areas count: the ones left with "Leave the rest" say nothing either way (L3)
        'gentle', count(*) filter (where (p.a ->> 'n')::int >= 3) * 2 > count(*) filter (where p.a ->> 'n' is not null)
          and count(*) filter (where (p.b ->> 'n')::int >= 3) * 2 > count(*) filter (where p.b ->> 'n' is not null))
      from pair p)
    else (
      select jsonb_build_object(
        'count', count(*) filter (where j.verdict = 'aligned'),
        'total', count(*) filter (where j.verdict in ('aligned', 'chat')),
        'gap', (select g.id from judged g where g.verdict = 'chat'
                order by array_position(array['scale', 'rank', 'choice'], g.kind), g.steps desc, g.shared, g.position limit 1),
        'items', coalesce(jsonb_agg(jsonb_build_object('id', j.id, 'verdict', j.verdict) order by j.position), '[]'))
      from judged j)
    end
  into v_out;
  return v_out;
end
$$;

-- L4: get_round says when another check-up's experiment is running.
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
    -- L4: an older check-up does not offer to replace a week that a later one started
    'newer_experiment', exists (
      select 1 from public.game_experiments e
      where e.couple_id = v_couple and e.round_id <> v_round.id and e.status <> 'changed'
        and e.ends_on >= private.couple_day_at(v_couple, now()) and e.created_at > v_round.completed_at),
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

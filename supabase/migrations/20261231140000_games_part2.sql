-- M15: Explore and games, part 2 (docs/plan/M15-explore-games-2.md, docs/design/02-backend.md 4.10,
-- 13-explore-games.md 4.5 to 4.7 and 10). Same Page, Wish List and Grow Together, the one-week experiment, the pause word,
-- What we've learned and the charts of Our games. Functions that already existed are replaced whole; what changed in them
-- is named above each one.

-- Tables ---------------------------------------------------------------------------------------------------------------

-- The check-up's second half: which area I want to grow (the key of a prompt in the round) and my wish for it.
create table public.game_growth (
  round_id uuid not null references public.game_rounds (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  focus_area text not null,
  wish text not null check (char_length(wish) between 1 and 200),
  created_at timestamptz not null default now(),
  primary key (round_id, user_id)
);

create table public.game_experiments (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  round_id uuid not null references public.game_rounds (id) on delete cascade,
  area text not null,
  title text not null check (char_length(title) between 1 and 200),
  from_user_id uuid references public.profiles (id) on delete set null,
  starts_on date not null,
  ends_on date not null,
  status text not null default 'active' check (status in ('active', 'tried', 'not_tried', 'changed')),
  status_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
-- one experiment at a time: a new one turns the one before it into 'changed'
create unique index game_experiments_one_active_idx on public.game_experiments (couple_id) where status = 'active';
create index game_experiments_couple_idx on public.game_experiments (couple_id, created_at desc);

create table public.game_couple_prefs (
  couple_id uuid primary key references public.couples (id) on delete cascade,
  pause_word text check (char_length(pause_word) between 1 and 30),
  pause_word_set_by uuid references public.profiles (id) on delete set null,
  updated_at timestamptz not null default now()
);

alter table public.game_growth enable row level security;
alter table public.game_experiments enable row level security;
alter table public.game_couple_prefs enable row level security;
revoke all on public.game_growth, public.game_experiments, public.game_couple_prefs from anon, authenticated;
grant select on public.game_growth, public.game_experiments, public.game_couple_prefs to authenticated;

-- The partner reads my wish once both have finished.
create policy game_growth_select_revealed on public.game_growth for select to authenticated
  using ((select private.my_game_round(round_id)) and (user_id = (select auth.uid())
    or exists (select 1 from public.game_rounds r where r.id = round_id and r.status = 'complete')));
create policy game_experiments_select_member on public.game_experiments for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy game_couple_prefs_select_member on public.game_couple_prefs for select to authenticated
  using (couple_id = (select private.my_couple_id()));

update public.game_types set active = true where key in ('same_page', 'wish_list', 'grow_together');

-- Drawing --------------------------------------------------------------------------------------------------------------

-- What a round of this deck can use. A check-up asks every area that fits the couple, whatever the comfort level: nobody
-- sees the other's ratings, and the same check-up every month is the point.
create function private.game_prompt_fits(d public.game_decks, p public.game_prompts, p_couple uuid, p_cap int) returns boolean
language sql stable security definer set search_path = ''
as $$
  select case when d.flow = 'checkup'
    then p.active and (cardinality(p.stage_tags) = 0 or p.stage_tags && private.game_couple_stages(p_couple))
    else private.game_eligible(d.type_key, p, p_cap) end
$$;

-- The lowest comfort level at which the deck has enough for a round; null when it never has.
create function private.game_opens_at(d public.game_decks, p_couple uuid) returns int
language sql stable security definer set search_path = ''
as $$
  select min(cap) from generate_series(1, 3) cap
  where (select count(*) from public.game_prompts p where p.deck_id = d.id and private.game_prompt_fits(d, p, p_couple, cap)) >= 4
$$;

-- Free couples have one check-up per calendar month (couple time zone): the day the next one opens, null when it is open.
-- A check-up that was ended before both finished gives the month back.
create function private.game_checkup_free_from(d public.game_decks, p_couple uuid) returns date
language sql stable security definer set search_path = ''
as $$
  select (date_trunc('month', private.couple_day_at(p_couple, now())) + interval '1 month')::date
  where d.flow = 'checkup' and not public.is_premium(p_couple) and exists (
    select 1 from public.game_rounds r join public.game_decks x on x.id = r.deck_id and x.flow = 'checkup'
    where r.couple_id = p_couple and r.status <> 'ended'
      and date_trunc('month', private.couple_day_at(p_couple, r.created_at)) = date_trunc('month', private.couple_day_at(p_couple, now())))
$$;

alter function private.draw_round(uuid) rename to draw_round_mixed;

create function private.draw_round(p_round uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds;
  v_deck public.game_decks;
begin
  select * into v_round from public.game_rounds r where r.id = p_round;
  select * into v_deck from public.game_decks d where d.id = v_round.deck_id;
  if v_deck.flow <> 'checkup' then
    perform private.draw_round_mixed(p_round);
    return;
  end if;
  insert into public.game_round_prompts (round_id, position, prompt_id, rev, seen_before)
  select v_round.id, row_number() over (order by p.sort, p.key), p.id, p.rev, s.seen_at
  from public.game_prompts p
  left join public.game_seen s on s.couple_id = v_round.couple_id and s.prompt_id = p.id
  where p.deck_id = v_deck.id and private.game_prompt_fits(v_deck, p, v_round.couple_id, v_round.depth_cap);
  insert into public.game_seen (couple_id, prompt_id, round_id, seen_at)
  select v_round.couple_id, rp.prompt_id, v_round.id, now() from public.game_round_prompts rp where rp.round_id = v_round.id
  on conflict (couple_id, prompt_id) do update set round_id = excluded.round_id, seen_at = excluded.seen_at;
end
$$;

-- Changed: a check-up's monthly limit and its size (every area), and what counts as enough prompts.
create or replace function public.start_round(deck_key text, mode text default 'async') returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_deck public.game_decks;
  v_type public.game_types;
  v_round public.game_rounds;
  v_cap int;
  v_eligible int;
  v_free_from date;
begin
  if start_round.mode is null or start_round.mode not in ('async', 'live') then
    raise exception 'FLOVE:INVALID:mode';
  end if;
  select d.* into v_deck from public.game_decks d where d.key = deck_key and d.active;
  select t.* into v_type from public.game_types t where t.key = v_deck.type_key and t.active;
  if v_deck.id is null or v_type.key is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if start_round.mode = 'live' and not v_type.live_ok then
    raise exception 'FLOVE:INVALID:mode';
  end if;

  -- Both may tap Start at once: the couple row serialises them, so the second gets the first one's round.
  perform 1 from public.couples c where c.id = v_couple for update;
  select r.* into v_round from public.game_rounds r
  where r.couple_id = v_couple and r.deck_id = v_deck.id and r.status = 'active';
  if found then
    -- "Together now" on a round nobody has played yet: play that one live.
    if start_round.mode = 'live' and v_round.mode = 'async' and not exists (
      select 1 from public.game_answers a join public.game_round_prompts rp on rp.id = a.round_prompt_id where rp.round_id = v_round.id
    ) then
      update public.game_rounds r set mode = 'live' where r.id = v_round.id;
    end if;
    return v_round.id;
  end if;

  if v_deck.premium and not public.is_premium(v_couple) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  v_free_from := private.game_checkup_free_from(v_deck, v_couple);
  if v_free_from is not null then
    raise exception 'FLOVE:LIMIT:grow_monthly';
  end if;
  v_cap := private.game_shared_comfort(v_couple);
  select count(*) into v_eligible from public.game_prompts p
  where p.deck_id = v_deck.id and private.game_prompt_fits(v_deck, p, v_couple, v_cap);
  if v_eligible < 4 then
    raise exception 'FLOVE:DECK_EMPTY';
  end if;

  insert into public.game_rounds (couple_id, deck_id, type_key, mode, depth_cap, size, started_by)
  values (v_couple, v_deck.id, v_deck.type_key, start_round.mode, v_cap, 
          case when v_deck.flow = 'checkup' then v_eligible else least(v_type.round_size, v_eligible) end, v_me)
  returning * into v_round;
  insert into public.game_round_players (round_id, user_id)
  select v_round.id, cm.user_id from public.couple_members cm where cm.couple_id = v_couple and cm.left_at is null;
  perform private.draw_round(v_round.id);
  perform private.emit(v_couple, v_me, 'game_changed', 'game', v_round.id, private.game_payload(v_round.id), true);
  return v_round.id;
end
$$;

-- Answers --------------------------------------------------------------------------------------------------------------

-- Changed: rank, consent and area_rating.
create or replace function private.check_game_value(p_kind text, p_body jsonb, p_value jsonb) returns jsonb
language plpgsql immutable set search_path = ''
as $$
declare
  v_text text;
  v_top text[];
begin
  if p_value is null or jsonb_typeof(p_value) <> 'object' then
    raise exception 'FLOVE:INVALID:value';
  end if;
  case p_kind
    when 'choice' then
      if (p_value ->> 'option') = any (private.game_option_keys(p_body)) then
        return jsonb_build_object('option', p_value ->> 'option');
      end if;
    when 'scale' then
      if (p_value ->> 'n') ~ '^[1-5]$' then
        return jsonb_build_object('n', (p_value ->> 'n')::int);
      end if;
    when 'who' then
      if (p_value ->> 'who') in ('me', 'partner', 'both') then
        return jsonb_build_object('who', p_value ->> 'who');
      end if;
    when 'text' then
      v_text := btrim(p_value ->> 'text', E' \t\r\n');
      if char_length(v_text) between 1 and 500 then
        return jsonb_build_object('text', v_text);
      end if;
    when 'rank' then
      if jsonb_typeof(p_value -> 'top') = 'array' then
        select array_agg(k) into v_top from jsonb_array_elements_text(p_value -> 'top') k;
        if cardinality(v_top) = 3 and v_top <@ private.game_option_keys(p_body)
           and (select count(distinct k) from unnest(v_top) k) = 3 then
          return jsonb_build_object('top', to_jsonb(v_top));
        end if;
      end if;
    when 'consent' then
      if (p_value ->> 'consent') in ('yes', 'maybe', 'no') then
        return jsonb_build_object('consent', p_value ->> 'consent');
      end if;
    when 'area_rating' then
      if (p_value ->> 'n') ~ '^[1-4]$' then
        return jsonb_build_object('n', (p_value ->> 'n')::int);
      end if;
    else null;
  end case;
  raise exception 'FLOVE:INVALID:value';
end
$$;

create function public.set_growth(round_id uuid, focus_area text, wish text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
  v_wish text := btrim(wish, E' \t\r\n');
begin
  if (select d.flow from public.game_decks d where d.id = v_round.deck_id) <> 'checkup' then
    raise exception 'FLOVE:INVALID:round';
  end if;
  if v_round.status <> 'active' or exists (
    select 1 from public.game_round_players p where p.round_id = v_round.id and p.user_id = auth.uid() and p.finished_at is not null) then
    raise exception 'FLOVE:INVALID:locked';
  end if;
  if not exists (select 1 from public.game_round_prompts rp join public.game_prompts p on p.id = rp.prompt_id
                 where rp.round_id = v_round.id and p.key = set_growth.focus_area) then
    raise exception 'FLOVE:INVALID:focus_area';
  end if;
  if v_wish is null or char_length(v_wish) not between 1 and 200 then
    raise exception 'FLOVE:INVALID:wish';
  end if;
  insert into public.game_growth as g (round_id, user_id, focus_area, wish)
  values (v_round.id, auth.uid(), set_growth.focus_area, v_wish)
  on conflict on constraint game_growth_pkey do update set focus_area = excluded.focus_area, wish = excluded.wish;
end
$$;

-- Changed: a check-up needs the wish before it is finished.
create or replace function public.finish_turn(round_id uuid) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
  v_me uuid := auth.uid();
  v_rows int;
begin
  if v_round.status <> 'active' then
    return v_round.status;
  end if;
  if private.game_done_count(v_round.id, v_me) < v_round.size then
    raise exception 'FLOVE:INVALID:unanswered';
  end if;
  if (select d.flow from public.game_decks d where d.id = v_round.deck_id) = 'checkup'
     and not exists (select 1 from public.game_growth g where g.round_id = v_round.id and g.user_id = v_me) then
    raise exception 'FLOVE:INVALID:growth';
  end if;
  update public.game_round_players p set finished_at = now()
  where p.round_id = v_round.id and p.user_id = v_me and p.finished_at is null;
  get diagnostics v_rows = row_count;
  if v_rows = 0 then
    return v_round.status;
  end if;
  perform private.note_activity(v_round.couple_id, private.couple_day_at(v_round.couple_id, now()), v_me, 'game');

  if exists (select 1 from public.game_round_players p where p.round_id = v_round.id and p.finished_at is null) then
    perform private.emit(v_round.couple_id, v_me, 'game_turn', 'game', v_round.id, private.game_payload(v_round.id));
    return 'active';
  end if;
  update public.game_rounds r set status = 'complete', completed_at = now(), premium_at_finish = public.is_premium(v_round.couple_id)
  where r.id = v_round.id;
  perform private.store_game_results(v_round.id);
  perform private.emit(v_round.couple_id, v_me, 'game_finished', 'game', v_round.id, private.game_payload(v_round.id));
  return 'complete';
end
$$;

-- Results --------------------------------------------------------------------------------------------------------------

-- Same rules version: the results of the first four types are what they were.
alter function private.game_results(uuid) rename to game_results_pairs;

-- same_page and the talk decks: `aligned`, `chat`, `both` (two texts) per card, and the one biggest gap: the widest slider
-- first, then the rank with the fewest shared picks, then two different choices.
-- wish_list: only the cards both said yes to. Nothing about any other card is stored.
-- check-up: the areas both rated 1 or 2, whether both picked the same area, and `gentle` when both rated most areas low.
-- No rating, and nothing that says who rated what.
create function private.game_results(p_round uuid) returns jsonb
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
        'gentle', count(*) filter (where (p.a ->> 'n')::int >= 3) * 2 > v_round.size
          and count(*) filter (where (p.b ->> 'n')::int >= 3) * 2 > v_round.size)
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

-- Reading --------------------------------------------------------------------------------------------------------------

-- Every wish both said yes to, once, with the round it was last shared in.
create function private.game_shared_wishes(p_couple uuid)
returns table (round_prompt_id uuid, round_id uuid, body jsonb, area text, at timestamptz)
language sql stable security definer set search_path = ''
as $$
  select distinct on (rp.prompt_id) rp.id, r.id, v.body, v.area, r.completed_at
  from public.game_rounds r
  join public.game_results g on g.round_id = r.id
  cross join lateral jsonb_array_elements(g.summary -> 'items') i
  join public.game_round_prompts rp on rp.id = (i ->> 'id')::uuid
  join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
  where r.couple_id = p_couple and r.type_key = 'wish_list' and r.status = 'complete'
  order by rp.prompt_id, r.completed_at desc
$$;

-- My wish always, the partner's once both have finished.
create function private.game_growth_json(r public.game_rounds, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_object_agg(case when g.user_id = p_me then 'mine' else 'theirs' end,
    jsonb_build_object('focus_area', g.focus_area, 'wish', g.wish))
  from public.game_growth g where g.round_id = r.id and (g.user_id = p_me or r.status = 'complete')
$$;

-- What an area card of a round said.
create function private.game_area_card(p_round uuid, p_key text) returns table (title text, icon text)
language sql stable security definer set search_path = ''
as $$
  select v.body ->> 'self', v.body ->> 'icon'
  from public.game_round_prompts rp
  join public.game_prompts p on p.id = rp.prompt_id and p.key = p_key
  join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
  where rp.round_id = p_round
$$;

-- The experiment on What we've learned, or the one of a round: the newest that was not replaced, until two weeks after its
-- week. The area's title and icon are what was on the card; the wishes are what "Change it" offers.
create function private.game_experiment_json(p_couple uuid, p_round uuid default null) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('id', e.id, 'round_id', e.round_id, 'area', e.area, 'title', e.title, 'from', e.from_user_id,
    'starts_on', e.starts_on, 'ends_on', e.ends_on, 'status', e.status, 'status_by', e.status_by,
    'today', private.couple_day_at(p_couple, now()),
    'area_title', b.title, 'icon', b.icon,
    'wishes', (select coalesce(jsonb_agg(jsonb_build_object('user', g.user_id, 'focus_area', g.focus_area, 'wish', g.wish,
                 'area_title', x.title, 'icon', x.icon) order by g.created_at), '[]')
               from public.game_growth g
               left join lateral private.game_area_card(g.round_id, g.focus_area) x on true
               where g.round_id = e.round_id))
  from public.game_experiments e
  left join lateral private.game_area_card(e.round_id, e.area) b on true
  where e.couple_id = p_couple and e.status <> 'changed' and (p_round is null or e.round_id = p_round)
    and (p_round is not null or e.ends_on >= private.couple_day_at(p_couple, now()) - 14)
  order by e.created_at desc limit 1
$$;

-- Rounds per type, and every Know Me round with its guesses in sync, oldest first.
create function private.game_timeline(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'by_type', (select coalesce(jsonb_object_agg(x.type_key, x.n), '{}') from (
      select r.type_key, count(*) as n from public.game_rounds r
      where r.couple_id = p_couple and r.status = 'complete' group by r.type_key) x),
    'know_me', (select coalesce(jsonb_agg(jsonb_build_object('at', r.completed_at, 'count', g.summary -> 'count',
                  'total', g.summary -> 'total') order by r.completed_at), '[]')
                from public.game_rounds r join public.game_results g on g.round_id = r.id
                where r.couple_id = p_couple and r.type_key = 'know_me' and r.status = 'complete'))
$$;

-- Changed: `flow`.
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
    'can_nudge', r.status = 'active' and them.finished_at is null and (me.last_nudged_at is null
      or private.couple_day_at(r.couple_id, me.last_nudged_at) < private.couple_day_at(r.couple_id, now())),
    'opened', case when r.status = 'active' and (r.mode = 'live' or r.type_key = 'deep_talk') then (
      select count(*) from public.game_round_prompts rp where rp.round_id = r.id and private.game_prompt_open(rp.id)) else 0 end)
  from public.game_decks d
  left join public.game_round_players me on me.round_id = r.id and me.user_id = p_me
  left join public.game_round_players them on them.round_id = r.id and them.user_id <> p_me
  where d.id = r.deck_id
$$;

-- Changed: `flow`, the level the deck opens at, and when the next free check-up starts. A check-up has no "seen".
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
    'new_since_last', count(*) filter (where p.created_at > (select at from last_round)),
    'min_depth', coalesce(min(p.depth), 1), 'max_depth', coalesce(max(p.depth), 1),
    'last_played_at', (select at from last_round),
    'open_round', (select r.id from public.game_rounds r where r.couple_id = p_couple and r.deck_id = d.id and r.status = 'active'))
  from p
$$;

-- Changed: shared wishes.
create or replace function private.game_story(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  with done as (
    select r.id, r.type_key, r.completed_at, g.summary
    from public.game_rounds r join public.game_results g on g.round_id = r.id
    where r.couple_id = p_couple and r.status = 'complete'
  )
  select jsonb_build_object(
    'rounds', count(*),
    'learned', coalesce(sum((d.summary ->> 'new')::int) filter (where d.type_key = 'know_me'), 0),
    'wishes', (select count(*) from private.game_shared_wishes(p_couple)),
    'reactions', (select count(*) from public.game_reactions x
                  join public.game_round_prompts rp on rp.id = x.round_prompt_id
                  join public.game_rounds r on r.id = rp.round_id where r.couple_id = p_couple),
    'first_at', min(d.completed_at),
    'trend', (select coalesce(jsonb_agg(jsonb_build_object('at', t.completed_at, 'count', t.summary -> 'count',
                'total', t.summary -> 'total') order by t.completed_at), '[]')
              from (select * from done where type_key = 'know_me' and (summary ->> 'total')::int > 0
                    order by completed_at desc limit 12) t))
  from done d
$$;

-- Changed: the wishes, the round's experiment and the couple's pause word.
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
        'id', rp.id, 'position', rp.position, 'kind', v.kind, 'depth', v.depth, 'area', v.area, 'special', p.special,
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

-- Changed: the charts.
create or replace function public.game_history(before timestamptz default null, max_rows int default 20, type_key text default null)
returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
begin
  return jsonb_build_object(
    'rounds', (select coalesce(jsonb_agg(private.game_history_json(x, v_me) order by x.completed_at desc, x.id), '[]') from (
      select h.* from private.game_history_open(v_couple) h
      where (game_history.before is null or h.completed_at < game_history.before)
        and (game_history.type_key is null or h.type_key = game_history.type_key)
      order by h.completed_at desc, h.id limit least(greatest(max_rows, 1), 50)) x),
    'hidden', (select count(*) from public.game_rounds r where r.couple_id = v_couple and r.status = 'complete')
      - (select count(*) from private.game_history_open(v_couple)),
    'story', private.game_story(v_couple),
    -- the charts are for Premium (D-G04) and come with the first page only
    'timeline', case when before is null and public.is_premium(v_couple) then private.game_timeline(v_couple) end);
end
$$;

-- What we've learned. Free couples get the love map, the counts and the current experiment; the lists are Premium (D-G04).
create function public.learned_summary() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_premium boolean := public.is_premium(v_couple);
  v_checkup uuid := (
    select r.id from public.game_rounds r join public.game_decks d on d.id = r.deck_id and d.flow = 'checkup'
    where r.couple_id = v_couple and r.status = 'complete' order by r.completed_at desc limit 1);
  v_strengths jsonb;
begin
  select coalesce(jsonb_agg(jsonb_build_object('title', v.body ->> 'self', 'icon', v.body ->> 'icon', 'area', v.area)
           order by rp.position), '[]') into v_strengths
  from public.game_results g cross join lateral jsonb_array_elements(g.summary -> 'items') i
  join public.game_round_prompts rp on rp.id = (i ->> 'id')::uuid
  join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
  where g.round_id = v_checkup;

  return jsonb_build_object(
    'premium', v_premium,
    'story', private.game_story(v_couple),
    -- Explored: different cards both of us answered. Wishes and ratings count as asked, so a pass there stays private.
    'areas', (
      with explored as (
        select v.area, count(distinct rp.prompt_id) as n
        from public.game_rounds r
        join public.game_round_prompts rp on rp.round_id = r.id
        join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
        where r.couple_id = v_couple and r.status = 'complete'
          and (v.kind in ('consent', 'area_rating') or (
            select count(distinct a.user_id) from public.game_answers a where a.round_prompt_id = rp.id and a.value is not null) = 2)
        group by v.area
      ), sync as (
        select a.key as area, sum((a.value ->> 'same')::int) as same, sum((a.value ->> 'total')::int) as total
        from public.game_rounds r join public.game_results g on g.round_id = r.id
        cross join lateral jsonb_each(g.summary -> 'areas') a
        where r.couple_id = v_couple and r.status = 'complete' and r.type_key = 'know_me'
        group by a.key
      )
      select coalesce(jsonb_object_agg(e.area, jsonb_build_object('explored', e.n, 'same', coalesce(s.same, 0),
        'total', coalesce(s.total, 0))), '{}')
      from explored e left join sync s using (area)),
    'learned', case when v_premium then (
      select coalesce(jsonb_agg(x.card order by x.at desc, x.n), '[]') from (
        select r.completed_at as at, i.n, jsonb_build_object('id', rp.id, 'round_id', r.id, 'about', i.item -> 'about',
          'value', i.item -> 'value', 'kind', v.kind, 'area', v.area, 'body', v.body, 'at', r.completed_at) as card
        from public.game_rounds r
        join public.game_results g on g.round_id = r.id
        cross join lateral jsonb_array_elements(g.summary -> 'learned') with ordinality as i(item, n)
        join public.game_round_prompts rp on rp.id = (i.item ->> 'id')::uuid
        join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
        where r.couple_id = v_couple and r.status = 'complete' and r.type_key = 'know_me'
        order by r.completed_at desc, i.n limit 60) x) end,
    'strengths', case when v_premium then v_strengths end,
    'strength_count', jsonb_array_length(v_strengths),
    'wishes', case when v_premium then (
      select coalesce(jsonb_agg(jsonb_build_object('id', w.round_prompt_id, 'round_id', w.round_id, 'title', w.body ->> 'self',
        'icon', w.body ->> 'icon', 'area', w.area, 'at', w.at) order by w.at desc, w.round_prompt_id), '[]')
      from private.game_shared_wishes(v_couple) w) end,
    'experiment', private.game_experiment_json(v_couple));
end
$$;

-- Experiments and the pause word ---------------------------------------------------------------------------------------

-- Turns one of the two wishes of a finished check-up into this week's experiment. The one before it becomes 'changed';
-- starting the same wish twice on a day is the same experiment.
create function public.start_experiment(round_id uuid, from_user_id uuid) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
  v_me uuid := auth.uid();
  v_today date := private.couple_day_at(v_round.couple_id, now());
  v_growth public.game_growth;
  v_id uuid;
begin
  if v_round.status <> 'complete' then
    raise exception 'FLOVE:INVALID:status';
  end if;
  select g.* into v_growth from public.game_growth g
  where g.round_id = v_round.id and g.user_id = start_experiment.from_user_id;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- both may tap at once: the couple row serialises them
  perform 1 from public.couples c where c.id = v_round.couple_id for update;
  select e.id into v_id from public.game_experiments e
  where e.couple_id = v_round.couple_id and e.status = 'active' and e.round_id = v_round.id
    and e.from_user_id = v_growth.user_id and e.starts_on = v_today;
  if found then
    return v_id;
  end if;
  update public.game_experiments e set status = 'changed', status_by = v_me, updated_at = now()
  where e.couple_id = v_round.couple_id and (e.status = 'active' or (e.status = 'not_tried' and e.ends_on >= v_today));
  insert into public.game_experiments (couple_id, round_id, area, title, from_user_id, starts_on, ends_on)
  values (v_round.couple_id, v_round.id, v_growth.focus_area, v_growth.wish, v_growth.user_id, v_today, v_today + 6)
  returning id into v_id;
  perform private.emit(v_round.couple_id, v_me, 'game_experiment_set', 'game', v_round.id,
    private.game_payload(v_round.id) || jsonb_build_object('area_title',
      (select x.title from private.game_area_card(v_round.id, v_growth.focus_area) x)));
  return v_id;
end
$$;

-- "Did we try it this week?" Yes: tried. Not yet: not_tried, and it can still become tried. Either partner answers.
create function public.set_experiment_status(id uuid, status text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_round uuid;
begin
  if set_experiment_status.status is null or set_experiment_status.status not in ('tried', 'not_tried', 'changed') then
    raise exception 'FLOVE:INVALID:status';
  end if;
  update public.game_experiments e set status = set_experiment_status.status, status_by = auth.uid(), updated_at = now()
  where e.id = set_experiment_status.id and e.couple_id = v_couple and e.status <> 'changed'
  returning e.round_id into v_round;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, auth.uid(), 'game_changed', 'game', v_round, private.game_payload(v_round), true);
end
$$;

create function public.set_pause_word(text text) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_word text := btrim(set_pause_word.text, E' \t\r\n');
begin
  if v_word is null or char_length(v_word) not between 1 and 30 then
    raise exception 'FLOVE:INVALID:pause_word';
  end if;
  insert into public.game_couple_prefs as p (couple_id, pause_word, pause_word_set_by, updated_at)
  values (v_couple, v_word, auth.uid(), now())
  on conflict (couple_id) do update
    set pause_word = excluded.pause_word, pause_word_set_by = excluded.pause_word_set_by, updated_at = now();
  return v_word;
end
$$;

-- Grants ---------------------------------------------------------------------------------------------------------------

revoke execute on function
  private.game_prompt_fits(public.game_decks, public.game_prompts, uuid, int), private.game_opens_at(public.game_decks, uuid),
  private.game_checkup_free_from(public.game_decks, uuid), private.draw_round(uuid), private.game_results(uuid),
  private.game_shared_wishes(uuid), private.game_growth_json(public.game_rounds, uuid),
  private.game_experiment_json(uuid, uuid), private.game_area_card(uuid, text), private.game_timeline(uuid)
  from public, anon, authenticated;
revoke execute on function
  public.set_growth(uuid, text, text), public.start_experiment(uuid, uuid), public.set_experiment_status(uuid, text),
  public.set_pause_word(text), public.learned_summary()
  from public, anon;
grant execute on function
  public.set_growth(uuid, text, text), public.start_experiment(uuid, uuid), public.set_experiment_status(uuid, text),
  public.set_pause_word(text), public.learned_summary()
  to authenticated;

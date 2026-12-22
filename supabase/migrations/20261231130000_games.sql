-- M14: Explore and games, part 1 (docs/design/02-backend.md §4.10, docs/design/13-explore-games.md).
-- Catalog (types, decks, prompts, insert-only revisions), play (rounds, answers, reactions, results, seen), the reveal
-- rule, drawing a round, results for the first four types, the functions the app calls, the private realtime channel,
-- feed events and pushes. Same Page, Wish List and Grow Together exist as inactive types until M15.

-- Catalog --------------------------------------------------------------------------------------------------------------

create table public.game_types (
  key text primary key,
  sort int not null,
  round_size int not null,
  round_min int not null default 4,
  round_max int not null,
  live_ok boolean not null default false,
  active boolean not null default false
);

insert into public.game_types (key, sort, round_size, round_min, round_max, live_ok, active) values
  ('know_me', 1, 8, 4, 8, true, true),
  ('this_or_that', 2, 12, 4, 12, true, true),
  ('most_likely', 3, 10, 4, 10, true, true),
  ('deep_talk', 4, 6, 4, 6, true, true),
  ('same_page', 5, 8, 4, 8, false, false),
  ('wish_list', 6, 12, 4, 12, false, false),
  ('grow_together', 7, 8, 4, 13, false, false);

create table public.game_decks (
  id uuid primary key default gen_random_uuid(),
  key text not null unique check (key ~ '^[a-z0-9-]{1,60}$'),
  type_key text not null references public.game_types (key),
  premium boolean not null default false,
  sort int not null default 0,
  flow text not null default 'standard' check (flow in ('standard', 'checkup')),
  art_key text,
  stage_tags text[] not null default '{}',
  active boolean not null default true,
  origin text not null default 'seed' check (origin in ('seed', 'admin')),
  seed_hash text,
  admin_edited_at timestamptz,
  title text not null check (char_length(title) between 1 and 40),
  description text not null check (char_length(description) between 1 and 140),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  check (flow = 'standard' or type_key = 'grow_together')
);
create index game_decks_type_idx on public.game_decks (type_key, sort);

create table public.game_prompts (
  id uuid primary key default gen_random_uuid(),
  deck_id uuid not null references public.game_decks (id),
  key text not null unique check (key ~ '^[a-z0-9_]{1,60}$'),
  sort int not null default 0,
  kind text not null check (kind in ('choice', 'scale', 'who', 'text', 'rank', 'consent', 'area_rating')),
  depth smallint not null check (depth between 1 and 3),
  area text not null,
  area2 text,
  tone text not null check (tone in ('playful', 'warm', 'reflective', 'growth')),
  measure text not null check (measure in ('preference', 'perception', 'satisfaction', 'wish')),
  sensitivity text not null default 'normal' check (sensitivity in ('normal', 'sensitive', 'consent')),
  guess_safe boolean not null default false,
  stage_tags text[] not null default '{}',
  ai_eligible boolean not null default true,
  special text,
  active boolean not null default true,
  rev int not null default 1,
  origin text not null default 'seed' check (origin in ('seed', 'admin')),
  seed_hash text,
  admin_edited_at timestamptz,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index game_prompts_deck_idx on public.game_prompts (deck_id) where active;

create table public.game_prompt_revisions (
  prompt_id uuid not null references public.game_prompts (id),
  rev int not null,
  kind text not null,
  depth smallint not null,
  area text not null,
  area2 text,
  tone text not null,
  measure text not null,
  ai_eligible boolean not null,
  body jsonb not null,
  created_at timestamptz not null default now(),
  primary key (prompt_id, rev)
);

-- A revision is what somebody was asked: it never changes and never goes away.
create function private.game_revisions_insert_only() returns trigger
language plpgsql set search_path = ''
as $$
begin
  raise exception 'FLOVE:INVALID:revision_immutable';
end
$$;
create trigger game_prompt_revisions_insert_only
  before update or delete on public.game_prompt_revisions
  for each row execute function private.game_revisions_insert_only();

-- Play -----------------------------------------------------------------------------------------------------------------

create table public.game_prefs (
  user_id uuid primary key references public.profiles (id) on delete cascade,
  comfort smallint not null default 2 check (comfort between 1 and 3),
  insights_consent_at timestamptz,
  updated_at timestamptz not null default now()
);

create table public.game_rounds (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  deck_id uuid not null references public.game_decks (id),
  type_key text not null references public.game_types (key),
  mode text not null check (mode in ('async', 'live')),
  status text not null default 'active' check (status in ('active', 'complete', 'ended')),
  depth_cap smallint not null check (depth_cap between 1 and 3),
  size smallint not null,
  premium_at_finish boolean,
  started_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  completed_at timestamptz,
  ended_at timestamptz,
  ended_by uuid references public.profiles (id) on delete set null
);
create unique index game_rounds_one_open_idx on public.game_rounds (couple_id, deck_id) where status = 'active';
create index game_rounds_history_idx on public.game_rounds (couple_id, completed_at desc) where status = 'complete';

create table public.game_round_players (
  round_id uuid not null references public.game_rounds (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  finished_at timestamptz,
  revealed_at timestamptz,
  last_nudged_at timestamptz,
  primary key (round_id, user_id)
);

create table public.game_round_prompts (
  id uuid primary key default gen_random_uuid(),
  round_id uuid not null references public.game_rounds (id) on delete cascade,
  position smallint not null,
  prompt_id uuid not null,
  rev int not null,
  -- when the couple saw this prompt before this round; ending the round puts it back
  seen_before timestamptz,
  unique (round_id, position),
  unique (round_id, prompt_id),
  foreign key (prompt_id, rev) references public.game_prompt_revisions (prompt_id, rev)
);
create index game_round_prompts_prompt_idx on public.game_round_prompts (prompt_id);

create table public.game_answers (
  round_prompt_id uuid not null references public.game_round_prompts (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  role text not null check (role in ('self', 'guess')),
  value jsonb,
  passed boolean not null default false,
  locale text not null default 'en',
  private_insights boolean not null default false,
  answered_at timestamptz not null default now(),
  deleted_at timestamptz,
  primary key (round_prompt_id, user_id, role),
  check (value is null or not passed),
  check (value is not null or passed or deleted_at is not null)
);

create table public.game_reactions (
  round_prompt_id uuid not null references public.game_round_prompts (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  reaction text not null check (reaction in ('love', 'laugh', 'wow', 'proud')),
  created_at timestamptz not null default now(),
  primary key (round_prompt_id, user_id)
);

create table public.game_results (
  round_id uuid primary key references public.game_rounds (id) on delete cascade,
  summary jsonb not null,
  rules_version int not null,
  computed_at timestamptz not null default now()
);

create table public.game_seen (
  couple_id uuid not null references public.couples (id) on delete cascade,
  prompt_id uuid not null references public.game_prompts (id),
  round_id uuid references public.game_rounds (id) on delete set null,
  seen_at timestamptz not null default now(),
  primary key (couple_id, prompt_id)
);

-- Helpers --------------------------------------------------------------------------------------------------------------

create function private.game_roles(p_type text) returns text[]
language sql immutable set search_path = ''
as $$ select case when p_type = 'know_me' then array['self', 'guess'] else array['self'] end $$;

-- Both partners' level counts: the lower one is the couple's shared level.
create function private.game_shared_comfort(p_couple uuid) returns smallint
language sql stable security definer set search_path = ''
as $$
  select coalesce(min(coalesce(p.comfort, 2)), 2)::smallint
  from public.couple_members cm
  left join public.game_prefs p on p.user_id = cm.user_id
  where cm.couple_id = p_couple and cm.left_at is null
$$;

-- What a deck can offer at a comfort level.
create function private.game_eligible(p_type text, p_prompt public.game_prompts, p_cap int) returns boolean
language sql immutable set search_path = ''
as $$
  select p_prompt.active and p_prompt.depth <= p_cap
    and (p_type <> 'know_me' or p_prompt.guess_safe)
    and (p_prompt.sensitivity <> 'sensitive' or p_cap = 3)
$$;

-- Has this person answered or passed the prompt in every role?
create function private.game_prompt_done(p_round_prompt uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select (select count(*) from public.game_answers a where a.round_prompt_id = p_round_prompt and a.user_id = p_user)
    >= (select cardinality(private.game_roles(r.type_key))
        from public.game_round_prompts rp join public.game_rounds r on r.id = rp.round_id where rp.id = p_round_prompt)
$$;

-- Is the card open for both? A finished round opens every card. Live rounds and Deep Talk open a card once both have
-- answered it in every role; in a live Know Me the guess comes after the partner's own answer, so "same role" alone
-- would show the answer that is about to be guessed.
create function private.game_prompt_open(p_round_prompt uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1
    from public.game_round_prompts rp
    join public.game_rounds r on r.id = rp.round_id
    where rp.id = p_round_prompt
      and (r.status = 'complete'
        or ((r.mode = 'live' or r.type_key = 'deep_talk')
          and not exists (
            select 1 from public.game_round_players p
            where p.round_id = r.id and not private.game_prompt_done(rp.id, p.user_id))))
  )
$$;

-- The reveal rule: my rows always; a partner row once the card is open, and never for consent and area ratings.
create function private.game_answer_visible(p_round_prompt uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1
    from public.game_round_prompts rp
    join public.game_rounds r on r.id = rp.round_id
    join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    where rp.id = p_round_prompt and r.couple_id = private.my_couple_id()
      and (p_user = auth.uid()
        or (v.kind not in ('consent', 'area_rating') and private.game_prompt_open(rp.id)))
  )
$$;

create function private.my_game_round(p_round uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.game_rounds r where r.id = p_round and r.couple_id = private.my_couple_id())
$$;

create function private.my_game_prompt(p_round_prompt uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1 from public.game_round_prompts rp join public.game_rounds r on r.id = rp.round_id
    where rp.id = p_round_prompt and r.couple_id = private.my_couple_id())
$$;

-- RLS ------------------------------------------------------------------------------------------------------------------

alter table public.game_types enable row level security;
alter table public.game_decks enable row level security;
alter table public.game_prompts enable row level security;
alter table public.game_prompt_revisions enable row level security;
alter table public.game_prefs enable row level security;
alter table public.game_rounds enable row level security;
alter table public.game_round_players enable row level security;
alter table public.game_round_prompts enable row level security;
alter table public.game_answers enable row level security;
alter table public.game_reactions enable row level security;
alter table public.game_results enable row level security;
alter table public.game_seen enable row level security;

revoke all on public.game_types, public.game_decks, public.game_prompts, public.game_prompt_revisions,
  public.game_prefs, public.game_rounds, public.game_round_players, public.game_round_prompts, public.game_answers,
  public.game_reactions, public.game_results, public.game_seen from anon, authenticated;
grant select on public.game_types, public.game_decks, public.game_prompts, public.game_prompt_revisions,
  public.game_prefs, public.game_rounds, public.game_round_players, public.game_round_prompts,
  public.game_reactions, public.game_results, public.game_seen to authenticated;
-- `private_insights` is the owner's business: the partner can't select it, get_round returns it for my own answers.
grant select (round_prompt_id, user_id, role, value, passed, answered_at, deleted_at) on public.game_answers to authenticated;

create policy game_types_select on public.game_types for select to authenticated using (true);
create policy game_decks_select on public.game_decks for select to authenticated using (true);
create policy game_prompts_select on public.game_prompts for select to authenticated using (true);
create policy game_prompt_revisions_select on public.game_prompt_revisions for select to authenticated using (true);
create policy game_prefs_select_own on public.game_prefs for select to authenticated using (user_id = (select auth.uid()));
create policy game_rounds_select_member on public.game_rounds for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy game_round_players_select_member on public.game_round_players for select to authenticated
  using (private.my_game_round(round_id));
create policy game_round_prompts_select_member on public.game_round_prompts for select to authenticated
  using (private.my_game_round(round_id));
create policy game_answers_select_revealed on public.game_answers for select to authenticated
  using (private.game_answer_visible(round_prompt_id, user_id));
create policy game_reactions_select_member on public.game_reactions for select to authenticated
  using (private.my_game_prompt(round_prompt_id));
create policy game_results_select_member on public.game_results for select to authenticated
  using (private.my_game_round(round_id));
create policy game_seen_select_member on public.game_seen for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- The private channel of a couple: who is in Explore or in a round, and the "flip" signal of live rounds.
create policy games_channel_read on realtime.messages for select to authenticated
  using (extension in ('presence', 'broadcast')
    and (select realtime.topic()) = 'games:' || (select private.my_couple_id())::text);
create policy games_channel_write on realtime.messages for insert to authenticated
  with check (extension in ('presence', 'broadcast')
    and (select realtime.topic()) = 'games:' || (select private.my_couple_id())::text);

-- Seeding and editing content ------------------------------------------------------------------------------------------

create function private.game_option_keys(p_body jsonb) returns text[]
language sql immutable set search_path = ''
as $$
  select coalesce(array_agg(o ->> 'key' order by o ->> 'key'), '{}'::text[])
  from jsonb_array_elements(coalesce(p_body -> 'options', '[]'::jsonb)) as o
$$;

-- Every edit is a new revision; older rounds keep pointing at theirs. What an answer means (the kind and the option
-- keys) can't change once somebody was asked.
create function private.revise_prompt(
  p_prompt uuid, p_kind text, p_depth int, p_area text, p_area2 text, p_tone text, p_measure text, p_ai boolean, p_body jsonb
) returns int
language plpgsql security definer set search_path = ''
as $$
declare
  v_old public.game_prompt_revisions;
  v_rev int;
begin
  perform 1 from public.game_prompts p where p.id = p_prompt for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  select r.* into v_old from public.game_prompt_revisions r where r.prompt_id = p_prompt order by r.rev desc limit 1;
  if (v_old.kind <> p_kind or private.game_option_keys(v_old.body) <> private.game_option_keys(p_body))
     and exists (select 1 from public.game_round_prompts rp where rp.prompt_id = p_prompt) then
    raise exception 'FLOVE:INVALID:prompt_kind';
  end if;
  v_rev := v_old.rev + 1;
  insert into public.game_prompt_revisions (prompt_id, rev, kind, depth, area, area2, tone, measure, ai_eligible, body)
  values (p_prompt, v_rev, p_kind, p_depth, p_area, p_area2, p_tone, p_measure, p_ai, p_body);
  update public.game_prompts set kind = p_kind, depth = p_depth, area = p_area, area2 = p_area2, tone = p_tone,
    measure = p_measure, ai_eligible = p_ai, rev = v_rev, updated_at = now()
  where id = p_prompt;
  return v_rev;
end
$$;

create function private.seed_game_deck(
  p_key text, p_type text, p_premium boolean, p_sort int, p_flow text, p_art text, p_stage text[], p_active boolean,
  p_title text, p_description text, p_hash text
) returns void
language sql security definer set search_path = ''
as $$
  insert into public.game_decks (key, type_key, premium, sort, flow, art_key, stage_tags, active, title, description, seed_hash)
  values (p_key, p_type, p_premium, p_sort, p_flow, p_art, p_stage, p_active, p_title, p_description, p_hash)
  on conflict (key) do update set premium = excluded.premium, sort = excluded.sort, flow = excluded.flow,
    art_key = excluded.art_key, stage_tags = excluded.stage_tags, active = excluded.active, title = excluded.title,
    description = excluded.description, seed_hash = excluded.seed_hash, updated_at = now()
  where public.game_decks.origin = 'seed' and public.game_decks.admin_edited_at is null
    and public.game_decks.seed_hash is distinct from excluded.seed_hash
$$;

create function private.seed_game_prompt(
  p_deck text, p_key text, p_sort int, p_kind text, p_depth int, p_area text, p_area2 text, p_tone text, p_measure text,
  p_sensitivity text, p_guess_safe boolean, p_stage text[], p_ai boolean, p_special text, p_active boolean, p_body jsonb,
  p_hash text
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_deck uuid := (select d.id from public.game_decks d where d.key = p_deck);
  v_old public.game_prompts;
  v_rev public.game_prompt_revisions;
  v_id uuid;
begin
  if v_deck is null then
    raise exception 'FLOVE:INVALID:deck %', p_deck;
  end if;
  select p.* into v_old from public.game_prompts p where p.key = p_key;
  if not found then
    insert into public.game_prompts (deck_id, key, sort, kind, depth, area, area2, tone, measure, sensitivity, guess_safe,
      stage_tags, ai_eligible, special, active, seed_hash)
    values (v_deck, p_key, p_sort, p_kind, p_depth, p_area, p_area2, p_tone, p_measure, p_sensitivity, p_guess_safe,
      p_stage, p_ai, p_special, p_active, p_hash)
    returning id into v_id;
    insert into public.game_prompt_revisions (prompt_id, rev, kind, depth, area, area2, tone, measure, ai_eligible, body)
    values (v_id, 1, p_kind, p_depth, p_area, p_area2, p_tone, p_measure, p_ai, p_body);
    return;
  end if;
  if v_old.origin <> 'seed' or v_old.admin_edited_at is not null or v_old.seed_hash is not distinct from p_hash then
    return;
  end if;
  select r.* into v_rev from public.game_prompt_revisions r where r.prompt_id = v_old.id and r.rev = v_old.rev;
  if (v_rev.kind, v_rev.depth::int, v_rev.area, coalesce(v_rev.area2, ''), v_rev.tone, v_rev.measure, v_rev.ai_eligible, v_rev.body)
     is distinct from (p_kind, p_depth, p_area, coalesce(p_area2, ''), p_tone, p_measure, p_ai, p_body) then
    perform private.revise_prompt(v_old.id, p_kind, p_depth, p_area, p_area2, p_tone, p_measure, p_ai, p_body);
  end if;
  update public.game_prompts set deck_id = v_deck, sort = p_sort, sensitivity = p_sensitivity, guess_safe = p_guess_safe,
    stage_tags = p_stage, special = p_special, active = p_active, seed_hash = p_hash, updated_at = now()
  where id = v_old.id;
end
$$;

-- Drawing a round (13-explore-games.md §7.6) ---------------------------------------------------------------------------

-- The stages a couple is in. `living_situation` is free text on the profile; either partner's word counts.
create function private.game_couple_stages(p_couple uuid) returns text[]
language sql stable security definer set search_path = ''
as $$
  select array_remove(array[
    case when bool_or(p.living_situation in ('apart', 'long_distance', 'living_apart')) then 'long_distance' end,
    case when bool_or(p.living_situation in ('together', 'living_together')) then 'living_together' end,
    case when (select c.together_since > current_date - interval '6 months' from public.couples c where c.id = p_couple)
      then 'new' end
  ], null)
  from public.couple_members cm join public.profiles p on p.id = cm.user_id
  where cm.couple_id = p_couple and cm.left_at is null
$$;

create function private.draw_round(p_round uuid) returns void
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

  -- Deep Talk first fills every rung with fresh prompts (an even share each); whatever is missing comes from the
  -- general rule below. The other types have no rungs.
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
        and (v_rung = 0 or (p.depth = v_rung and s.prompt_id is null))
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

-- Results (rules version 1) ----------------------------------------------------------------------------------------------

-- One item per card, in order, plus the totals. Verdicts: know_me per guess `same`, `close`, `new`; this_or_that `same`,
-- `debate`; most_likely `agree`, `both_me`, `differ`; deep_talk `both`. A card without two real answers has none.
create function private.game_results(p_round uuid) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_round public.game_rounds;
  v_items jsonb;
  v_learned jsonb;
  v_areas jsonb;
  v_total int;
  v_same int;
  v_close int;
  v_extra int;
begin
  select * into v_round from public.game_rounds r where r.id = p_round;

  if v_round.type_key = 'know_me' then
    with g as (
      select rp.id, rp.position, v.area, gu.user_id as guesser, se.user_id as about, se.value,
        case when gu.value is null or se.value is null then null
             when v.kind = 'scale' then case abs((gu.value ->> 'n')::int - (se.value ->> 'n')::int)
               when 0 then 'same' when 1 then 'close' else 'new' end
             when gu.value = se.value then 'same' else 'new' end as verdict
      from public.game_round_prompts rp
      join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
      join public.game_answers gu on gu.round_prompt_id = rp.id and gu.role = 'guess'
      join public.game_answers se on se.round_prompt_id = rp.id and se.role = 'self' and se.user_id <> gu.user_id
      where rp.round_id = p_round
    ), cards as (
      select g.id, g.position, jsonb_object_agg(g.guesser, g.verdict) as guesses from g group by g.id, g.position
    ), areas as (
      select g.area, count(*) filter (where g.verdict <> 'new') as same, count(*) as total
      from g where g.verdict is not null group by g.area
    )
    select
      (select coalesce(jsonb_agg(jsonb_build_object('id', c.id, 'guesses', c.guesses) order by c.position), '[]') from cards c),
      (select coalesce(jsonb_agg(jsonb_build_object('id', g.id, 'about', g.about, 'value', g.value) order by g.position, g.about), '[]')
       from g where g.verdict = 'new'),
      (select coalesce(jsonb_object_agg(a.area, jsonb_build_object('same', a.same, 'total', a.total)), '{}') from areas a),
      (select count(*) from g where g.verdict is not null),
      (select count(*) from g where g.verdict in ('same', 'close')),
      (select count(*) from g where g.verdict = 'close')
    into v_items, v_learned, v_areas, v_total, v_same, v_close;
    return jsonb_build_object('count', v_same, 'total', v_total, 'close', v_close, 'new', v_total - v_same,
      'items', v_items, 'learned', v_learned, 'areas', v_areas);
  end if;

  with pair as (
    select rp.id, rp.position, a.value as a, b.value as b
    from public.game_round_prompts rp
    join public.game_rounds r on r.id = rp.round_id
    left join public.game_answers a on a.round_prompt_id = rp.id and a.role = 'self' and a.user_id = (
      select min(p.user_id::text)::uuid from public.game_round_players p where p.round_id = r.id)
    left join public.game_answers b on b.round_prompt_id = rp.id and b.role = 'self' and b.user_id = (
      select max(p.user_id::text)::uuid from public.game_round_players p where p.round_id = r.id)
    where rp.round_id = p_round
  ), judged as (
    select pair.id, pair.position,
      case when pair.a is null or pair.b is null then null
        when v_round.type_key = 'deep_talk' then 'both'
        when v_round.type_key = 'this_or_that' then case when pair.a = pair.b then 'same' else 'debate' end
        when v_round.type_key = 'most_likely' then case
          when pair.a ->> 'who' = 'me' and pair.b ->> 'who' = 'me' then 'both_me'
          when (pair.a ->> 'who', pair.b ->> 'who') in (('me', 'partner'), ('partner', 'me'), ('both', 'both')) then 'agree'
          else 'differ' end
      end as verdict
    from pair
  )
  select coalesce(jsonb_agg(jsonb_build_object('id', j.id, 'verdict', j.verdict) order by j.position), '[]'),
    count(*) filter (where j.verdict is not null),
    count(*) filter (where j.verdict in ('same', 'agree', 'both')),
    count(*) filter (where j.verdict = 'both_me')
  into v_items, v_total, v_same, v_extra
  from judged j;

  return case v_round.type_key
    when 'this_or_that' then jsonb_build_object('count', v_same, 'total', v_total, 'debates', v_total - v_same, 'items', v_items)
    when 'most_likely' then jsonb_build_object('count', v_same, 'total', v_total, 'both_me', v_extra,
      'differ', v_total - v_same - v_extra, 'items', v_items)
    else jsonb_build_object('count', v_same, 'total', v_round.size, 'items', v_items) end;
end
$$;

create function private.store_game_results(p_round uuid) returns void
language sql security definer set search_path = ''
as $$
  insert into public.game_results (round_id, summary, rules_version, computed_at)
  values (p_round, private.game_results(p_round), 1, now())
  on conflict (round_id) do update set summary = excluded.summary, rules_version = excluded.rules_version, computed_at = now()
$$;

-- Reading --------------------------------------------------------------------------------------------------------------

-- Feed and push payload: keys, plus the deck title a row shows. Never an answer.
create function private.game_payload(p_round uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('round_id', r.id, 'type', r.type_key, 'deck', d.key, 'title', d.title)
  from public.game_rounds r join public.game_decks d on d.id = r.deck_id where r.id = p_round
$$;

create function private.game_done_count(p_round uuid, p_user uuid) returns int
language sql stable security definer set search_path = ''
as $$
  select count(*)::int from public.game_round_prompts rp where rp.round_id = p_round and private.game_prompt_done(rp.id, p_user)
$$;

-- What cards and headers show about a round, from the caller's side.
create function private.game_round_json(r public.game_rounds, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'id', r.id, 'type', r.type_key, 'deck', d.key, 'title', d.title, 'art', d.art_key, 'mode', r.mode, 'status', r.status,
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

create function private.game_history_json(r public.game_rounds, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.game_round_json(r, p_me) || jsonb_build_object(
    'summary', (select g.summary from public.game_results g where g.round_id = r.id),
    'reactions', (select count(*) from public.game_reactions x join public.game_round_prompts rp on rp.id = x.round_prompt_id
                  where rp.round_id = r.id),
    'threads', (select count(distinct m.subject_id) from public.thread_messages m
                join public.game_round_prompts rp on rp.id = m.subject_id
                where m.subject_type = 'game' and rp.round_id = r.id))
$$;

-- Free couples keep their last ten finished rounds, and every round they finished while premium.
create function private.game_history_open(p_couple uuid) returns setof public.game_rounds
language sql stable security definer set search_path = ''
as $$
  select r.* from (
    select x.id, row_number() over (order by x.completed_at desc, x.id) as n
    from public.game_rounds x where x.couple_id = p_couple and x.status = 'complete') ranked
  join public.game_rounds r on r.id = ranked.id
  where ranked.n <= 10 or r.premium_at_finish or public.is_premium(p_couple)
$$;

create function private.game_deck_json(d public.game_decks, p_couple uuid, p_cap int) returns jsonb
language sql stable security definer set search_path = ''
as $$
  with last_round as (
    select max(r.created_at) as at from public.game_rounds r where r.couple_id = p_couple and r.deck_id = d.id
  ), p as (
    select gp.depth, gp.created_at, gp.kind, s.prompt_id is not null as seen,
           private.game_eligible(d.type_key, gp, p_cap) as eligible
    from public.game_prompts gp
    left join public.game_seen s on s.couple_id = p_couple and s.prompt_id = gp.id
    where gp.deck_id = d.id and gp.active
  )
  select jsonb_build_object(
    'key', d.key, 'type', d.type_key, 'title', d.title, 'description', d.description, 'premium', d.premium, 'sort', d.sort,
    'art', d.art_key,
    'total', count(*), 'seen', count(*) filter (where p.seen),
    'eligible', count(*) filter (where p.eligible),
    'fresh', count(*) filter (where p.eligible and not p.seen),
    'new_since_last', count(*) filter (where p.created_at > (select at from last_round)),
    'min_depth', coalesce(min(p.depth), 1), 'max_depth', coalesce(max(p.depth), 1),
    'last_played_at', (select at from last_round),
    'open_round', (select r.id from public.game_rounds r where r.couple_id = p_couple and r.deck_id = d.id and r.status = 'active'))
  from p
$$;

create function private.require_couple() returns uuid
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid;
begin
  perform private.require_user();
  v_couple := private.my_couple_id();
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  return v_couple;
end
$$;

create function public.explore_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_cap int := private.game_shared_comfort(v_couple);
begin
  return jsonb_build_object(
    'premium', public.is_premium(v_couple),
    'comfort', v_cap,
    'my_comfort', coalesce((select p.comfort from public.game_prefs p where p.user_id = v_me), 2),
    'types', (select jsonb_agg(jsonb_build_object('key', t.key, 'round_size', t.round_size, 'live_ok', t.live_ok) order by t.sort)
              from public.game_types t where t.active),
    'decks', (select coalesce(jsonb_agg(private.game_deck_json(d, v_couple, v_cap) order by t.sort, d.sort), '[]')
              from public.game_decks d join public.game_types t on t.key = d.type_key where d.active and t.active),
    'open', (select coalesce(jsonb_agg(private.game_round_json(r, v_me) order by r.created_at desc), '[]')
             from public.game_rounds r where r.couple_id = v_couple and r.status = 'active'),
    'reveal', (select coalesce(jsonb_agg(private.game_round_json(r, v_me) order by r.completed_at desc), '[]')
               from public.game_rounds r join public.game_round_players p on p.round_id = r.id and p.user_id = v_me
               where r.couple_id = v_couple and r.status = 'complete' and p.revealed_at is null),
    'recent', (select coalesce(jsonb_agg(private.game_history_json(x, v_me) order by x.completed_at desc), '[]') from (
                 select r.* from public.game_rounds r where r.couple_id = v_couple and r.status = 'complete'
                 order by r.completed_at desc limit 3) x),
    'story', private.game_story(v_couple));
end
$$;

-- Team numbers since the first round. The trend is Know Me only: guesses in sync per round, oldest first, last twelve.
create function private.game_story(p_couple uuid) returns jsonb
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

create function public.deck_prompts(deck_key text) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_cap int := private.game_shared_comfort(v_couple);
  v_deck public.game_decks;
begin
  select d.* into v_deck from public.game_decks d join public.game_types t on t.key = d.type_key and t.active
  where d.key = deck_key and d.active;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  return (
    with p as (
      select gp.id, gp.depth, gp.sort, gp.area, gp.created_at, v.body ->> 'self' as text, s.seen_at,
             row_number() over (partition by s.seen_at is null
               order by (not private.game_eligible(v_deck.type_key, gp, v_cap)), md5(gp.id::text || v_couple::text)) as n
      from public.game_prompts gp
      join public.game_prompt_revisions v on v.prompt_id = gp.id and v.rev = gp.rev
      left join public.game_seen s on s.couple_id = v_couple and s.prompt_id = gp.id
      where gp.deck_id = v_deck.id and gp.active
    )
    select jsonb_build_object(
      'deck', private.game_deck_json(v_deck, v_couple, v_cap),
      'seen', coalesce(jsonb_agg(jsonb_build_object('text', p.text, 'depth', p.depth, 'area', p.area) order by p.seen_at desc, p.sort)
                filter (where p.seen_at is not null), '[]'),
      'teasers', coalesce(jsonb_agg(jsonb_build_object('text', p.text, 'depth', p.depth, 'area', p.area) order by p.n)
                filter (where p.seen_at is null and p.n <= 3), '[]'),
      'remaining', greatest(count(*) filter (where p.seen_at is null) - 3, 0))
    from p);
end
$$;

create function public.get_round(round_id uuid) returns jsonb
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

create function public.game_history(before timestamptz default null, max_rows int default 20, type_key text default null)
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
    'story', private.game_story(v_couple));
end
$$;

-- Playing --------------------------------------------------------------------------------------------------------------

create function public.set_game_comfort(level int) returns int
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  if level is null or level not between 1 and 3 then
    raise exception 'FLOVE:INVALID:level';
  end if;
  insert into public.game_prefs (user_id, comfort) values (auth.uid(), level)
  on conflict (user_id) do update set comfort = excluded.comfort, updated_at = now();
  return private.game_shared_comfort(v_couple);
end
$$;

create function public.start_round(deck_key text, mode text default 'async') returns uuid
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
  v_cap := private.game_shared_comfort(v_couple);
  select count(*) into v_eligible from public.game_prompts p
  where p.deck_id = v_deck.id and private.game_eligible(v_deck.type_key, p, v_cap);
  if v_eligible < 4 then
    raise exception 'FLOVE:DECK_EMPTY';
  end if;

  insert into public.game_rounds (couple_id, deck_id, type_key, mode, depth_cap, size, started_by)
  values (v_couple, v_deck.id, v_deck.type_key, start_round.mode, v_cap, least(v_type.round_size, v_eligible), v_me)
  returning * into v_round;
  insert into public.game_round_players (round_id, user_id)
  select v_round.id, cm.user_id from public.couple_members cm where cm.couple_id = v_couple and cm.left_at is null;
  perform private.draw_round(v_round.id);
  perform private.emit(v_couple, v_me, 'game_changed', 'game', v_round.id, private.game_payload(v_round.id), true);
  return v_round.id;
end
$$;

-- The value of an answer, checked against what was asked; returns it in its stored form.
create function private.check_game_value(p_kind text, p_body jsonb, p_value jsonb) returns jsonb
language plpgsql immutable set search_path = ''
as $$
declare
  v_text text;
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
    else null;  -- the other kinds arrive with their types in M15
  end case;
  raise exception 'FLOVE:INVALID:value';
end
$$;

-- Locks the card and says whether the caller may still write on it.
create function private.lock_game_prompt(p_round_prompt uuid) returns public.game_rounds
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_round public.game_rounds;
begin
  select r.* into v_round from public.game_rounds r join public.game_round_prompts rp on rp.round_id = r.id
  where rp.id = p_round_prompt and r.couple_id = v_couple;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- the round row serialises both partners' answers, so a card opens exactly once
  select r.* into v_round from public.game_rounds r where r.id = v_round.id for update;
  if v_round.status <> 'active'
     or exists (select 1 from public.game_round_players p where p.round_id = v_round.id and p.user_id = auth.uid() and p.finished_at is not null)
     or private.game_prompt_open(p_round_prompt) then
    raise exception 'FLOVE:INVALID:locked';
  end if;
  return v_round;
end
$$;

create function private.after_game_answer(p_round public.game_rounds, p_round_prompt uuid) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if private.game_prompt_open(p_round_prompt) then
    perform private.emit(p_round.couple_id, auth.uid(), 'game_changed', 'game', p_round.id, private.game_payload(p_round.id), true);
  end if;
end
$$;

create function public.answer(round_prompt_id uuid, role text, value jsonb) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_prompt(round_prompt_id);
  v_rev public.game_prompt_revisions;
begin
  if answer.role is null or answer.role <> all (private.game_roles(v_round.type_key)) then
    raise exception 'FLOVE:INVALID:role';
  end if;
  select v.* into v_rev from public.game_prompt_revisions v
  join public.game_round_prompts rp on rp.prompt_id = v.prompt_id and rp.rev = v.rev where rp.id = answer.round_prompt_id;
  insert into public.game_answers as a (round_prompt_id, user_id, role, value, passed, locale)
  values (answer.round_prompt_id, auth.uid(), answer.role, private.check_game_value(v_rev.kind, v_rev.body, answer.value), false,
          coalesce((select p.locale from public.profiles p where p.id = auth.uid()), 'en'))
  on conflict on constraint game_answers_pkey do update
    set value = excluded.value, passed = false, answered_at = now(), deleted_at = null, locale = excluded.locale;
  perform private.after_game_answer(v_round, answer.round_prompt_id);
end
$$;

-- Without a role the whole card is passed (Know Me: my answer and my guess).
create function public.pass_prompt(round_prompt_id uuid, role text default null) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_prompt(round_prompt_id);
begin
  if pass_prompt.role is not null and pass_prompt.role <> all (private.game_roles(v_round.type_key)) then
    raise exception 'FLOVE:INVALID:role';
  end if;
  insert into public.game_answers as a (round_prompt_id, user_id, role, value, passed, locale)
  select pass_prompt.round_prompt_id, auth.uid(), x, null, true,
         coalesce((select p.locale from public.profiles p where p.id = auth.uid()), 'en')
  from unnest(private.game_roles(v_round.type_key)) as x
  where pass_prompt.role is null or x = pass_prompt.role
  on conflict on constraint game_answers_pkey do update
    set value = null, passed = true, answered_at = now(), deleted_at = null;
  perform private.after_game_answer(v_round, pass_prompt.round_prompt_id);
end
$$;

create function private.lock_game_round(p_round uuid) returns public.game_rounds
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_round public.game_rounds;
begin
  select r.* into v_round from public.game_rounds r where r.id = p_round and r.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  return v_round;
end
$$;

-- Returns the round's status after my turn. Safe to repeat (the phone's queue may send it twice).
create function public.finish_turn(round_id uuid) returns text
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

create function public.mark_revealed(round_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
begin
  if v_round.status = 'complete' then
    update public.game_round_players p set revealed_at = now()
    where p.round_id = v_round.id and p.user_id = auth.uid() and p.revealed_at is null;
  end if;
end
$$;

create function public.react(round_prompt_id uuid, reaction text default null) returns void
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

create function public.nudge_round(round_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
  v_me uuid := auth.uid();
begin
  if v_round.status <> 'active'
     or exists (select 1 from public.game_round_players p where p.round_id = v_round.id and p.user_id <> v_me and p.finished_at is not null) then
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

-- Prompts nobody answered go back to how the couple knew them before the round.
create function private.close_game_round(p_round uuid, p_by uuid) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  update public.game_rounds r set status = 'ended', ended_at = now(), ended_by = p_by where r.id = p_round and r.status = 'active';
  delete from public.game_seen s using public.game_round_prompts rp
  where s.round_id = p_round and rp.round_id = p_round and rp.prompt_id = s.prompt_id and rp.seen_before is null
    and not exists (select 1 from public.game_answers a where a.round_prompt_id = rp.id);
  update public.game_seen s set seen_at = rp.seen_before
  from public.game_round_prompts rp
  where s.round_id = p_round and rp.round_id = p_round and rp.prompt_id = s.prompt_id and rp.seen_before is not null
    and not exists (select 1 from public.game_answers a where a.round_prompt_id = rp.id);
end
$$;

create function public.end_round(round_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.game_rounds := private.lock_game_round(round_id);
begin
  if v_round.status = 'complete' then
    raise exception 'FLOVE:INVALID:status';
  end if;
  if v_round.status = 'active' then
    perform private.close_game_round(v_round.id, auth.uid());
    perform private.emit(v_round.couple_id, auth.uid(), 'game_changed', 'game', v_round.id, private.game_payload(v_round.id), true);
  end if;
end
$$;

-- My answer, my call: the value goes for both of us and the results are counted again without it.
create function public.delete_my_answer(round_prompt_id uuid, role text default 'self') returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_round_id uuid := (select rp.round_id from public.game_round_prompts rp where rp.id = delete_my_answer.round_prompt_id);
  v_round public.game_rounds := private.lock_game_round(v_round_id);
  v_rows int;
begin
  if not private.game_prompt_open(delete_my_answer.round_prompt_id) and v_round.status = 'active' then
    raise exception 'FLOVE:INVALID:status';  -- still sealed: change it or pass instead
  end if;
  update public.game_answers a set value = null, deleted_at = now()
  where a.round_prompt_id = delete_my_answer.round_prompt_id and a.user_id = auth.uid() and a.role = delete_my_answer.role
    and a.value is not null;
  get diagnostics v_rows = row_count;
  if v_rows = 0 then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_round.status = 'complete' then
    perform private.store_game_results(v_round.id);
  end if;
  perform private.emit(v_round.couple_id, auth.uid(), 'game_changed', 'game', v_round.id, private.game_payload(v_round.id), true);
end
$$;

create function public.set_answer_private(round_prompt_id uuid, role text, is_private boolean) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.require_couple();
  update public.game_answers a set private_insights = coalesce(is_private, false)
  where a.round_prompt_id = set_answer_private.round_prompt_id and a.user_id = auth.uid() and a.role = set_answer_private.role
    and private.my_game_prompt(a.round_prompt_id);
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
end
$$;

-- Unpairing ends open rounds.
create function private.games_end_on_unpair() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.close_game_round(r.id, null) from public.game_rounds r where r.couple_id = new.id and r.status = 'active';
  return new;
end
$$;
create trigger couples_end_games after update of status on public.couples
  for each row when (new.status = 'ended' and old.status <> 'ended') execute function private.games_end_on_unpair();

-- Tell me more ---------------------------------------------------------------------------------------------------------

-- Every branch of 20261231110000, plus games: a card has a thread once it is open.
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
    else false
  end
$$;

-- A thread row about a card carries its round, so the phone can open it (the subject is the card).
create function private.mark_game_thread() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  new.payload := coalesce(new.payload, '{}'::jsonb) || coalesce(
    (select private.game_payload(rp.round_id) from public.game_round_prompts rp where rp.id = new.subject_id), '{}'::jsonb);
  return new;
end
$$;
create trigger feed_events_mark_game_thread before insert on public.feed_events
  for each row when (new.type = 'thread_message' and new.subject_type = 'game') execute function private.mark_game_thread();

-- Pushes ---------------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter',
                         'event', 'round'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('game_turn', 'notif_game_turn_title', 'notif_game_turn_body', 'round', true),
  ('game_finished', 'notif_game_finished_title', 'notif_game_finished_body', 'round', true),
  ('game_nudge', 'notif_game_nudge_title', 'notif_game_nudge_body', 'round', true);

-- The outbox trigger of 20261231120300 with the games' links and titles.
create or replace function private.enqueue_push() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_push private.push_types;
  v_recipient uuid;
  v_actor_name text;
  v_pref boolean;
  v_status text;
  v_key text;
  v_link text;
  v_collapse text;
  v_args jsonb;
  v_body_key text;
  v_title_key text;
  v_just_me boolean;
  v_id uuid;
begin
  select pt.* into v_push from private.push_types pt where pt.type = new.type;
  if not found then
    return new;
  end if;

  select p.display_name into v_actor_name from public.profiles p where p.id = new.actor_id;
  v_link := case
    when new.type = 'thread_message' then
      case when new.subject_type = 'question' and new.subject_id is not null
        then 'flove://open/question/' || new.subject_id::text
        when new.subject_type = 'letter' and new.subject_id is not null
        then 'flove://open/letter/' || new.subject_id::text
        when new.subject_type = 'game' and new.payload ? 'round_id'
        then 'flove://open/round/' || (new.payload ->> 'round_id') || '/' || new.subject_id::text
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    -- "ready to reveal" replaces "your turn" of the same round
    when new.type in ('game_turn', 'game_finished', 'game_nudge') then 'game:' || new.subject_id::text
    else new.type end;
  v_args := case when new.actor_id is null then '{}'::jsonb
                 else jsonb_build_object('name', coalesce(v_actor_name, '')) end;
  if new.type = 'mood_set' and new.payload ? 'mood' then
    v_args := v_args || jsonb_build_object('mood', new.payload ->> 'mood');
  end if;
  -- M2 (review M11): the ask names the memory ("Ada would love to read your side of 'Kaş'").
  if new.type = 'memory_side_asked' and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M13: the event's title, for "Deniz planned Dinner"
  if new.type in ('event_created', 'event_updated') and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M14: the deck's title and the type, for "Little Things is ready to reveal"
  if new.type in ('game_turn', 'game_finished', 'game_nudge') then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''), 'type', coalesce(new.payload ->> 'type', ''));
  end if;
  -- M3 (review M13): a moved event whose answer was taken back asks for a new one
  v_body_key := case when new.type = 'event_updated' and new.payload ? 'reanswer'
    then 'notif_event_updated_reanswer_body' else v_push.body_key end;

  -- A "Just me" event (D-206): only its creator attends, and the partner still hears that it was added.
  v_just_me := new.type in ('event_created', 'event_updated')
    and exists (select 1 from public.events ev where ev.id = new.subject_id and ev.who = 'me');

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
      -- M13: a changed event is pushed only to the people it is for; a new one also tells the partner of a
      -- "Just me" event (D-181, D-206)
      and (new.type <> 'event_updated' or private.is_event_attendee(new.subject_id, cm.user_id))
  loop
    v_key := case new.type
      when 'question_answered' then 'question_answered:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      when 'new_day' then 'new_day:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      else new.type || ':' || new.id::text || ':' || v_recipient::text
    end;

    select (n.types ->> new.type)::boolean into v_pref
    from public.notification_prefs n where n.user_id = v_recipient;
    v_status := case when coalesce(v_pref, true) then 'pending' else 'skipped' end;

    v_title_key := v_push.title_key;
    if new.type = 'event_created' and v_just_me and not private.is_event_attendee(new.subject_id, v_recipient) then
      v_title_key := 'notif_event_added_title';
    end if;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_title_key, v_body_key, v_args,
      v_link, v_collapse, private.quiet_now(v_recipient, now()), v_key, v_status, now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null and v_status = 'pending' then
      perform private.post_push(v_id);
    end if;
  end loop;
  return new;
end
$$;

-- Grants ---------------------------------------------------------------------------------------------------------------

revoke execute on function
  private.game_revisions_insert_only(), private.game_roles(text), private.game_shared_comfort(uuid),
  private.game_eligible(text, public.game_prompts, int), private.game_prompt_done(uuid, uuid),
  private.game_prompt_open(uuid), private.game_answer_visible(uuid, uuid), private.my_game_round(uuid),
  private.my_game_prompt(uuid), private.game_option_keys(jsonb),
  private.revise_prompt(uuid, text, int, text, text, text, text, boolean, jsonb),
  private.seed_game_deck(text, text, boolean, int, text, text, text[], boolean, text, text, text),
  private.seed_game_prompt(text, text, int, text, int, text, text, text, text, text, boolean, text[], boolean, text, boolean, jsonb, text),
  private.game_couple_stages(uuid), private.draw_round(uuid), private.game_results(uuid),
  private.store_game_results(uuid), private.game_payload(uuid), private.game_done_count(uuid, uuid),
  private.game_round_json(public.game_rounds, uuid), private.game_history_json(public.game_rounds, uuid),
  private.game_history_open(uuid), private.game_deck_json(public.game_decks, uuid, int), private.require_couple(),
  private.game_story(uuid), private.check_game_value(text, jsonb, jsonb), private.lock_game_prompt(uuid),
  private.after_game_answer(public.game_rounds, uuid), private.lock_game_round(uuid),
  private.close_game_round(uuid, uuid), private.games_end_on_unpair(), private.mark_game_thread()
  from public, anon, authenticated;
-- used inside policies, which run as the caller
grant execute on function
  private.game_answer_visible(uuid, uuid), private.my_game_round(uuid), private.my_game_prompt(uuid)
  to authenticated;
revoke execute on function
  public.explore_state(), public.deck_prompts(text), public.get_round(uuid),
  public.game_history(timestamptz, int, text), public.set_game_comfort(int), public.start_round(text, text),
  public.answer(uuid, text, jsonb), public.pass_prompt(uuid, text), public.finish_turn(uuid),
  public.mark_revealed(uuid), public.react(uuid, text), public.nudge_round(uuid), public.end_round(uuid),
  public.delete_my_answer(uuid, text), public.set_answer_private(uuid, text, boolean)
  from public, anon;
grant execute on function
  public.explore_state(), public.deck_prompts(text), public.get_round(uuid),
  public.game_history(timestamptz, int, text), public.set_game_comfort(int), public.start_round(text, text),
  public.answer(uuid, text, jsonb), public.pass_prompt(uuid, text), public.finish_turn(uuid),
  public.mark_revealed(uuid), public.react(uuid, text), public.nudge_round(uuid), public.end_round(uuid),
  public.delete_my_answer(uuid, text), public.set_answer_private(uuid, text, boolean)
  to authenticated;

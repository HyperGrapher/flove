-- M16: Explore's extras (docs/plan/M16-explore-extras.md): the weekly check-in, date ideas, What fills your cup, the bucket
-- list and the repair guide. The same rules as the games: written only through functions, answered privately, opened
-- together, and a Maybe or a No never reaches the other person.

-- Content --------------------------------------------------------------------------------------------------------------

-- One English document each: 'checkin' (questions), 'cup' (the seven ways), 'repair' (the five steps).
create table public.explore_content (
  key text primary key check (key in ('checkin', 'cup', 'repair')),
  body jsonb not null check (jsonb_typeof(body) = 'object'),
  updated_at timestamptz not null default now()
);

create table public.date_ideas (
  id uuid primary key default gen_random_uuid(),
  key text not null unique check (key ~ '^[a-z][a-z0-9_]{1,39}$'),
  sort int not null,
  premium boolean not null default false,
  tags text[] not null default '{}'
    check (tags <@ array['apart', 'together', 'free', 'at_home', 'outside', 'planning']),
  duration text not null check (char_length(duration) between 1 and 12),
  icon text not null,
  active boolean not null default true,
  title text not null check (char_length(title) between 1 and 48),
  description text not null check (char_length(description) between 1 and 110)
);

create function private.seed_explore_content(p_key text, p_body jsonb) returns void
language sql security definer set search_path = ''
as $$
  insert into public.explore_content (key, body) values (p_key, p_body)
  on conflict (key) do update set body = excluded.body, updated_at = now()
$$;

create function private.seed_date_idea(
  p_key text, p_sort int, p_premium boolean, p_tags text[], p_duration text, p_icon text, p_active boolean, p_title text, p_text text
) returns void
language sql security definer set search_path = ''
as $$
  insert into public.date_ideas (key, sort, premium, tags, duration, icon, active, title, description)
  values (p_key, p_sort, p_premium, p_tags, p_duration, p_icon, p_active, p_title, p_text)
  on conflict (key) do update set sort = excluded.sort, premium = excluded.premium, tags = excluded.tags,
    duration = excluded.duration, icon = excluded.icon, active = excluded.active, title = excluded.title,
    description = excluded.description
$$;

-- Couple data ----------------------------------------------------------------------------------------------------------

create table public.checkins (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  week text not null check (week ~ '^\d{4}-W\d{2}$'),
  monday date not null,
  started_by uuid references public.profiles (id) on delete set null,
  -- the experiment this week asks about, fixed once the first answer is in
  experiment_id uuid references public.game_experiments (id) on delete set null,
  completed_at timestamptz,
  created_at timestamptz not null default now(),
  unique (couple_id, week)
);

create table public.checkin_players (
  checkin_id uuid not null references public.checkins (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  done_at timestamptz,
  revealed_at timestamptz,
  primary key (checkin_id, user_id)
);

-- One row per question of one check-in, so a reaction and a thread have something to belong to.
create table public.checkin_cards (
  id uuid primary key default gen_random_uuid(),
  checkin_id uuid not null references public.checkins (id) on delete cascade,
  question_key text not null,
  position smallint not null,
  question jsonb not null,
  unique (checkin_id, question_key)
);

create table public.checkin_answers (
  checkin_id uuid not null references public.checkins (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  question_key text not null,
  value jsonb not null,
  updated_at timestamptz not null default now(),
  primary key (checkin_id, user_id, question_key)
);

create table public.checkin_reactions (
  card_id uuid not null references public.checkin_cards (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  reaction text not null check (reaction in ('love', 'laugh', 'wow', 'proud')),
  created_at timestamptz not null default now(),
  primary key (card_id, user_id)
);

create table public.date_idea_votes (
  couple_id uuid not null references public.couples (id) on delete cascade,
  idea_id uuid not null references public.date_ideas (id) on delete cascade,
  user_id uuid not null references public.profiles (id) on delete cascade,
  vote text not null check (vote in ('yes', 'maybe', 'no')),
  voted_at timestamptz not null default now(),
  primary key (couple_id, idea_id, user_id)
);

create table public.bucket_items (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples (id) on delete cascade,
  created_by uuid references public.profiles (id) on delete set null,
  title text not null check (char_length(title) between 1 and 120),
  source text not null default 'manual' check (source in ('manual', 'wish_list', 'same_page', 'date_idea')),
  source_key text check (char_length(source_key) between 1 and 120),
  done_at timestamptz,
  done_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now(),
  check ((source = 'manual') = (source_key is null))
);
create index bucket_items_couple on public.bucket_items (couple_id, created_at desc);
create unique index bucket_items_source on public.bucket_items (couple_id, source, source_key) where source_key is not null;

-- Snapshots: a cup changes, so every result is kept and none is overwritten.
create table public.cup_results (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  scores jsonb not null,
  top3 text[] not null check (cardinality(top3) <= 3),
  created_at timestamptz not null default clock_timestamp()
);
create index cup_results_user on public.cup_results (user_id, created_at desc);

-- Helpers --------------------------------------------------------------------------------------------------------------

create function private.is_my_checkin(p_checkin uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.checkins c where c.id = p_checkin and c.couple_id = private.my_couple_id())
$$;

-- Opened: we have both finished it (the reveal rule of the check-in).
create function private.checkin_open(p_checkin uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.checkins c
                 where c.id = p_checkin and c.couple_id = private.my_couple_id() and c.completed_at is not null)
$$;

create function private.my_checkin_card_open(p_card uuid) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.checkin_cards k where k.id = p_card and private.checkin_open(k.checkin_id))
$$;

-- RLS ------------------------------------------------------------------------------------------------------------------

alter table public.explore_content enable row level security;
alter table public.date_ideas enable row level security;
alter table public.checkins enable row level security;
alter table public.checkin_players enable row level security;
alter table public.checkin_cards enable row level security;
alter table public.checkin_answers enable row level security;
alter table public.checkin_reactions enable row level security;
alter table public.date_idea_votes enable row level security;
alter table public.bucket_items enable row level security;
alter table public.cup_results enable row level security;

revoke all on public.explore_content, public.date_ideas, public.checkins, public.checkin_players, public.checkin_cards,
  public.checkin_answers, public.checkin_reactions, public.date_idea_votes, public.bucket_items, public.cup_results
  from anon, authenticated;
grant select on public.explore_content, public.date_ideas, public.checkins, public.checkin_players, public.checkin_cards,
  public.checkin_answers, public.checkin_reactions, public.date_idea_votes, public.bucket_items, public.cup_results
  to authenticated;

create policy explore_content_select on public.explore_content for select to authenticated using (true);
create policy date_ideas_select on public.date_ideas for select to authenticated using (true);
create policy checkins_select on public.checkins for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy checkin_players_select on public.checkin_players for select to authenticated
  using (private.is_my_checkin(checkin_id));
create policy checkin_cards_select on public.checkin_cards for select to authenticated
  using (private.is_my_checkin(checkin_id));
create policy checkin_answers_select on public.checkin_answers for select to authenticated
  using (private.is_my_checkin(checkin_id) and (user_id = (select auth.uid()) or private.checkin_open(checkin_id)));
create policy checkin_reactions_select on public.checkin_reactions for select to authenticated
  using (private.my_checkin_card_open(card_id));
-- Only my own votes: what we share is what date_idea_matches() returns.
create policy date_idea_votes_select_own on public.date_idea_votes for select to authenticated
  using (user_id = (select auth.uid()));
create policy bucket_items_select on public.bucket_items for select to authenticated
  using (couple_id = (select private.my_couple_id()));
-- Only my own snapshots: the partner reads my latest through cup_latest().
create policy cup_results_select_own on public.cup_results for select to authenticated
  using (user_id = (select auth.uid()));

-- The weekly check-in --------------------------------------------------------------------------------------------------

create function private.checkin_json(p_checkin uuid, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'id', c.id, 'week', c.week, 'monday', c.monday, 'open', c.completed_at is not null,
    'mine_done_at', (select p.done_at from public.checkin_players p where p.checkin_id = c.id and p.user_id = p_me),
    'revealed', exists (select 1 from public.checkin_players p where p.checkin_id = c.id and p.user_id = p_me and p.revealed_at is not null),
    'partner_done_at', (select p.done_at from public.checkin_players p where p.checkin_id = c.id and p.user_id <> p_me and p.done_at is not null limit 1),
    'cards', (
      select coalesce(jsonb_agg(jsonb_build_object('id', k.id, 'question', k.question || jsonb_build_object('key', k.question_key),
        'mine', (select a.value from public.checkin_answers a where a.checkin_id = c.id and a.user_id = p_me and a.question_key = k.question_key),
        'theirs', case when c.completed_at is not null then
          (select a.value from public.checkin_answers a where a.checkin_id = c.id and a.user_id <> p_me and a.question_key = k.question_key limit 1) end,
        'my_reaction', (select r.reaction from public.checkin_reactions r where r.card_id = k.id and r.user_id = p_me),
        'partner_reaction', (select r.reaction from public.checkin_reactions r where r.card_id = k.id and r.user_id <> p_me limit 1),
        'messages', (select count(*) from public.thread_messages m where m.subject_type = 'checkin' and m.subject_id = k.id)
      ) order by k.position), '[]')
      from public.checkin_cards k where k.checkin_id = c.id),
    'experiment', case when c.experiment_id is not null then (
      select jsonb_build_object('id', e.id, 'title', e.title, 'from', e.from_user_id, 'status', e.status, 'ends_on', e.ends_on)
      from public.game_experiments e where e.id = c.experiment_id) end)
  from public.checkins c where c.id = p_checkin
$$;

-- This week's check-in, made on the first visit. The questions are copied into it, so a later edit never changes what
-- was asked. An experiment that ran in this week is asked about too, if it is there before the first answer.
create function public.start_or_get_checkin() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_today date := private.couple_day_at(v_couple, now());
  v_monday date := date_trunc('week', v_today)::date;
  v_id uuid;
  v_experiment uuid;
  v_content jsonb := (select body from public.explore_content where key = 'checkin');
begin
  if v_content is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  insert into public.checkins (couple_id, week, monday, started_by)
  values (v_couple, to_char(v_today, 'IYYY"-W"IW'), v_monday, auth.uid())
  on conflict (couple_id, week) do nothing;
  select c.id into v_id from public.checkins c
  where c.couple_id = v_couple and c.week = to_char(v_today, 'IYYY"-W"IW') for update;

  insert into public.checkin_cards (checkin_id, question_key, position, question)
  select v_id, q ->> 'key', n, q - 'key' from jsonb_array_elements(v_content -> 'questions') with ordinality as x(q, n)
  where not exists (select 1 from public.checkin_cards k where k.checkin_id = v_id);

  if not exists (select 1 from public.checkin_answers a where a.checkin_id = v_id) then
    select e.id into v_experiment from public.game_experiments e
    where e.couple_id = v_couple and e.status <> 'changed' and e.starts_on <= v_today and e.ends_on >= v_monday
    order by e.created_at desc limit 1;
    update public.checkins c set experiment_id = v_experiment where c.id = v_id;
    delete from public.checkin_cards k where k.checkin_id = v_id and k.question_key = 'experiment';
    if v_experiment is not null then
      insert into public.checkin_cards (checkin_id, question_key, position, question)
      values (v_id, 'experiment', 99, (v_content -> 'experiment') || '{"kind": "experiment", "area": "shared_dreams"}');
    end if;
  end if;
  return private.checkin_json(v_id, auth.uid());
end
$$;

create function public.get_checkin(id uuid) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
begin
  if not private.is_my_checkin(get_checkin.id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  return private.checkin_json(get_checkin.id, auth.uid());
end
$$;

create function private.check_checkin_value(p_kind text, p_value jsonb) returns jsonb
language plpgsql immutable set search_path = ''
as $$
begin
  case p_kind
    when 'hearts' then
      if jsonb_typeof(p_value -> 'n') = 'number' and (p_value ->> 'n') in ('1', '2', '3', '4', '5') then
        return jsonb_build_object('n', (p_value ->> 'n')::int);
      end if;
    when 'text' then
      if jsonb_typeof(p_value -> 'text') = 'string' and char_length(btrim(p_value ->> 'text')) between 1 and 500 then
        return jsonb_build_object('text', btrim(p_value ->> 'text'));
      end if;
    when 'experiment' then
      if p_value ->> 'tried' in ('yes', 'not_yet', 'change') then
        return jsonb_build_object('tried', p_value ->> 'tried');
      end if;
    else null;
  end case;
  raise exception 'FLOVE:INVALID:value';
end
$$;

-- Saves my answers ({"question": value or null}); with `done` it also finishes my check-in. Hearts and the experiment need
-- an answer, words may stay empty. Once we are both done everything opens, and only then the experiment's status changes:
-- before that it would tell the partner what I said.
create function public.answer_checkin(id uuid, answers jsonb, done boolean default false) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_checkin public.checkins;
  v_row record;
  v_value jsonb;
  v_both boolean;
begin
  select c.* into v_checkin from public.checkins c where c.id = answer_checkin.id and c.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if exists (select 1 from public.checkin_players p where p.checkin_id = v_checkin.id and p.user_id = v_me and p.done_at is not null) then
    raise exception 'FLOVE:LOCKED';
  end if;
  if v_checkin.week <> to_char(private.couple_day_at(v_couple, now()), 'IYYY"-W"IW')
     and not exists (select 1 from public.checkin_players p where p.checkin_id = v_checkin.id and p.done_at > now() - interval '3 days') then
    raise exception 'FLOVE:EXPIRED';
  end if;
  if jsonb_typeof(answers) is distinct from 'object' then
    raise exception 'FLOVE:INVALID:value';
  end if;
  for v_row in select a.key, a.value, k.question ->> 'kind' as kind
               from jsonb_each(answers) a left join public.checkin_cards k on k.checkin_id = v_checkin.id and k.question_key = a.key
  loop
    if v_row.kind is null then
      raise exception 'FLOVE:INVALID:question';
    end if;
    if v_row.value = 'null'::jsonb then
      delete from public.checkin_answers a where a.checkin_id = v_checkin.id and a.user_id = v_me and a.question_key = v_row.key;
    else
      v_value := private.check_checkin_value(v_row.kind, v_row.value);
      insert into public.checkin_answers (checkin_id, user_id, question_key, value) values (v_checkin.id, v_me, v_row.key, v_value)
      on conflict (checkin_id, user_id, question_key) do update set value = excluded.value, updated_at = now();
    end if;
  end loop;

  if done then
    if exists (select 1 from public.checkin_cards k where k.checkin_id = v_checkin.id and k.question ->> 'kind' <> 'text'
               and not exists (select 1 from public.checkin_answers a where a.checkin_id = v_checkin.id and a.user_id = v_me
                               and a.question_key = k.question_key)) then
      raise exception 'FLOVE:INVALID:unanswered';
    end if;
    insert into public.checkin_players (checkin_id, user_id, done_at) values (v_checkin.id, v_me, now())
    on conflict (checkin_id, user_id) do update set done_at = now();
    v_both := (select count(*) from public.checkin_players p where p.checkin_id = v_checkin.id and p.done_at is not null) >= 2;
    if v_both then
      update public.checkins c set completed_at = now() where c.id = v_checkin.id;
      -- one Yes is a yes; a "tried" from What we've learned is never taken back
      update public.game_experiments e set updated_at = now(), status_by = v_me, status = case
          when exists (select 1 from public.checkin_answers a where a.checkin_id = v_checkin.id and a.value ->> 'tried' = 'yes')
            then 'tried' else 'not_tried' end
      where e.id = v_checkin.experiment_id and e.status in ('active', 'not_tried');
    end if;
    perform private.note_activity(v_couple, private.couple_day_at(v_couple, now()), v_me, 'checkin');
    perform private.emit(v_couple, v_me, 'checkin_done', 'checkin', v_checkin.id, jsonb_build_object('week', v_checkin.week, 'both', v_both));
  end if;
  return private.checkin_json(v_checkin.id, v_me);
end
$$;

create function public.mark_checkin_revealed(id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  if not private.checkin_open(mark_checkin_revealed.id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  update public.checkin_players p set revealed_at = coalesce(p.revealed_at, now())
  where p.checkin_id = mark_checkin_revealed.id and p.user_id = auth.uid();
end
$$;

create function public.react_checkin(card_id uuid, reaction text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  if not private.my_checkin_card_open(react_checkin.card_id) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if reaction is null then
    delete from public.checkin_reactions r where r.card_id = react_checkin.card_id and r.user_id = auth.uid();
  elsif reaction in ('love', 'laugh', 'wow', 'proud') then
    insert into public.checkin_reactions (card_id, user_id, reaction) values (react_checkin.card_id, auth.uid(), react_checkin.reaction)
    on conflict on constraint checkin_reactions_pkey do update set reaction = excluded.reaction, created_at = now();
  else
    raise exception 'FLOVE:INVALID:reaction';
  end if;
  perform private.emit(v_couple, auth.uid(), 'extras_changed', 'checkin',
    (select k.checkin_id from public.checkin_cards k where k.id = react_checkin.card_id), '{}', true);
end
$$;

-- "One more week": the same wish for seven more days from today. Pressed by both on one day it is still one week.
create function public.extend_experiment(id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_today date := private.couple_day_at(v_couple, now());
  v_round uuid;
begin
  update public.game_experiments e set starts_on = v_today, ends_on = v_today + 6, status = 'active', status_by = null, updated_at = now()
  where e.id = extend_experiment.id and e.couple_id = v_couple and e.status <> 'changed'
  returning e.round_id into v_round;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, auth.uid(), 'game_changed', 'game', v_round, private.game_payload(v_round), true);
end
$$;

-- Date ideas -----------------------------------------------------------------------------------------------------------

create function private.date_idea_json(i public.date_ideas) returns jsonb
language sql immutable set search_path = ''
as $$
  select jsonb_build_object('id', i.id, 'key', i.key, 'premium', i.premium, 'tags', i.tags, 'duration', i.duration, 'icon', i.icon,
    'title', i.title, 'text', i.description, 'sort', i.sort)
$$;

create function private.date_idea_match_ids(p_couple uuid) returns table (idea_id uuid, at timestamptz)
language sql stable security definer set search_path = ''
as $$
  select v.idea_id, max(v.voted_at)
  from public.date_idea_votes v
  join public.couple_members m on m.couple_id = v.couple_id and m.user_id = v.user_id and m.left_at is null
  where v.couple_id = p_couple and v.vote = 'yes'
  group by v.idea_id having count(*) = 2
$$;

create function public.date_idea_matches() returns jsonb
language sql stable security definer set search_path = ''
as $$
  select coalesce(jsonb_agg(private.date_idea_json(i) || jsonb_build_object('at', m.at) order by m.at desc, i.sort), '[]')
  from private.date_idea_match_ids(private.require_couple()) m join public.date_ideas i on i.id = m.idea_id
$$;

-- The ideas I have not voted on, in an order that is ours: both of us see it the same way, and it never tells what the
-- other voted. Living apart puts what works apart first. `filter` is a tag or null.
create function public.next_date_ideas(filter text default null, max_count int default 20) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_premium boolean := public.is_premium(v_couple);
  v_apart boolean := 'long_distance' = any (private.game_couple_stages(v_couple));
begin
  if filter is not null and filter not in ('apart', 'together', 'free', 'at_home', 'outside', 'planning') then
    raise exception 'FLOVE:INVALID:filter';
  end if;
  return jsonb_build_object(
    'ideas', (
      select coalesce(jsonb_agg(private.date_idea_json(x.idea) order by x.n), '[]') from (
        select i as idea, row_number() over (order by
          -- a fixed number from 0 to 1 per couple and idea; the ones that fit come a third earlier
          ('x' || left(md5(v_couple::text || i.key), 7))::bit(28)::int / 268435456.0
            - case when v_apart and 'apart' = any (i.tags) then 0.35 else 0 end, i.sort) as n
        from public.date_ideas i
        where i.active and (v_premium or not i.premium) and (filter is null or filter = any (i.tags))
          and not exists (select 1 from public.date_idea_votes v where v.couple_id = v_couple and v.idea_id = i.id and v.user_id = auth.uid())
        order by n limit least(greatest(max_count, 1), 200)) x),
    'apart', v_apart,
    'premium', v_premium,
    'locked', case when v_premium then 0 else (
      select count(*) from public.date_ideas i where i.active and i.premium
        and not exists (select 1 from public.date_idea_votes v where v.couple_id = v_couple and v.idea_id = i.id and v.user_id = auth.uid())) end);
end
$$;

-- Returns whether this made a match. Voting again changes my vote; a match is told once.
create function public.vote_date_idea(id uuid, vote text) returns boolean
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_idea public.date_ideas;
begin
  if vote_date_idea.vote is null or vote_date_idea.vote not in ('yes', 'maybe', 'no') then
    raise exception 'FLOVE:INVALID:vote';
  end if;
  select i.* into v_idea from public.date_ideas i where i.id = vote_date_idea.id and i.active;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_idea.premium and not public.is_premium(v_couple) then
    raise exception 'FLOVE:PREMIUM_REQUIRED';
  end if;
  -- one after the other: two yeses at the same moment make one match, seen by the second
  perform pg_advisory_xact_lock(hashtextextended(v_couple::text || v_idea.id::text, 0));
  insert into public.date_idea_votes (couple_id, idea_id, user_id, vote) values (v_couple, v_idea.id, auth.uid(), vote_date_idea.vote)
  on conflict (couple_id, idea_id, user_id) do update set vote = excluded.vote, voted_at = now();
  if vote_date_idea.vote <> 'yes' or not exists (select 1 from private.date_idea_match_ids(v_couple) m where m.idea_id = v_idea.id) then
    return false;
  end if;
  if not exists (select 1 from public.feed_events f where f.couple_id = v_couple and f.type = 'date_idea_match' and f.subject_id = v_idea.id) then
    perform private.emit(v_couple, auth.uid(), 'date_idea_match', 'date_idea', v_idea.id, jsonb_build_object('title', v_idea.title));
  end if;
  return true;
end
$$;

-- What fills your cup --------------------------------------------------------------------------------------------------

create function private.cup_json(r public.cup_results) returns jsonb
language sql immutable set search_path = ''
as $$
  select case when r.id is not null then jsonb_build_object('scores', r.scores, 'top3', r.top3, 'at', r.created_at) end
$$;

-- The latest of each of us and my earlier ones. The partner's opens once I have taken it too (answer privately, reveal
-- together), and only ever the latest.
create function public.cup_latest() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_partner uuid := private.partner_id(private.require_couple());
  v_mine public.cup_results;
  v_theirs public.cup_results;
begin
  select r.* into v_mine from public.cup_results r where r.user_id = auth.uid() order by r.created_at desc limit 1;
  select r.* into v_theirs from public.cup_results r where r.user_id = v_partner order by r.created_at desc limit 1;
  return jsonb_build_object(
    'mine', private.cup_json(v_mine),
    'partner', case when v_mine.id is not null then private.cup_json(v_theirs) end,
    'partner_done', v_theirs.id is not null,
    'earlier', (select coalesce(jsonb_agg(private.cup_json(x) order by x.created_at desc), '[]') from (
      select r.* from public.cup_results r where r.user_id = auth.uid() and r.id <> v_mine.id order by r.created_at desc limit 12) x));
end
$$;

create function public.save_cup_result(scores jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_ways jsonb := (select body -> 'ways' from public.explore_content where key = 'cup');
  v_clean jsonb;
  v_top text[];
begin
  if jsonb_typeof(scores) is distinct from 'object' or exists (
       select 1 from jsonb_array_elements(v_ways) w
       where coalesce(scores ->> (w ->> 'key'), '') not in ('0', '1', '2', '3', '4', '5')) then
    raise exception 'FLOVE:INVALID:scores';
  end if;
  -- the order of the list breaks ties; what gives nothing lately is never in the top three
  select jsonb_object_agg(w ->> 'key', (scores ->> (w ->> 'key'))::int),
         (array_agg(w ->> 'key' order by (scores ->> (w ->> 'key'))::int desc, n) filter (where (scores ->> (w ->> 'key'))::int > 0))[1:3]
    into v_clean, v_top
  from jsonb_array_elements(v_ways) with ordinality as x(w, n);
  insert into public.cup_results (user_id, scores, top3) values (auth.uid(), v_clean, coalesce(v_top, '{}'));
  perform private.emit(v_couple, auth.uid(), 'extras_changed', 'cup', null, '{}', true);
  return public.cup_latest();
end
$$;

-- The bucket list -----------------------------------------------------------------------------------------------------

-- A source is only what we share: a wish both of us said yes to, a Same Page card we both opened, a match. The title of a
-- wish and of an idea is ours, not the caller's. Adding the same thing twice gives the item that is there.
create function public.add_bucket_item(title text, source text default 'manual', source_key text default null) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_title text := btrim(title);
  v_id uuid;
begin
  if add_bucket_item.source = 'wish_list' then
    select left(w.body ->> 'self', 120) into v_title from private.game_shared_wishes(v_couple) w
    join public.game_round_prompts rp on rp.id = w.round_prompt_id join public.game_prompts p on p.id = rp.prompt_id
    where p.key = add_bucket_item.source_key;
  elsif add_bucket_item.source = 'date_idea' then
    select i.title into v_title from private.date_idea_match_ids(v_couple) m join public.date_ideas i on i.id = m.idea_id
    where i.key = add_bucket_item.source_key;
  elsif add_bucket_item.source = 'same_page' then
    if not exists (
      select 1 from public.game_rounds r join public.game_round_prompts rp on rp.round_id = r.id
      join public.game_prompts p on p.id = rp.prompt_id
      where r.couple_id = v_couple and r.type_key = 'same_page' and r.status = 'complete' and p.kind = 'rank'
        and p.key = split_part(add_bucket_item.source_key, ':', 1)) then
      v_title := null;
    end if;
  elsif add_bucket_item.source is distinct from 'manual' or add_bucket_item.source_key is not null then
    raise exception 'FLOVE:INVALID:source';
  end if;
  if v_title is null and add_bucket_item.source <> 'manual' then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_title is null or char_length(v_title) not between 1 and 120 then
    raise exception 'FLOVE:INVALID:title';
  end if;
  insert into public.bucket_items (couple_id, created_by, title, source, source_key)
  values (v_couple, auth.uid(), v_title, add_bucket_item.source, add_bucket_item.source_key)
  on conflict do nothing returning bucket_items.id into v_id;
  if v_id is null then
    return (select b.id from public.bucket_items b where b.couple_id = v_couple and b.source = add_bucket_item.source
              and b.source_key = add_bucket_item.source_key);
  end if;
  perform private.emit(v_couple, auth.uid(), 'bucket_item_added', 'bucket_item', v_id, jsonb_build_object('title', v_title));
  return v_id;
end
$$;

-- Ticks or unticks. `done` says which, so a tap that arrives twice does not undo itself.
create function public.toggle_bucket_item(id uuid, done boolean) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_item public.bucket_items;
begin
  select b.* into v_item from public.bucket_items b where b.id = toggle_bucket_item.id and b.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if (v_item.done_at is not null) = done then
    return;
  end if;
  update public.bucket_items b set done_at = case when done then now() end, done_by = case when done then auth.uid() end
  where b.id = v_item.id;
  if done and not exists (select 1 from public.feed_events f where f.couple_id = v_couple and f.type = 'bucket_item_done'
                          and f.subject_id = v_item.id and f.created_at > now() - interval '1 day') then
    perform private.emit(v_couple, auth.uid(), 'bucket_item_done', 'bucket_item', v_item.id, jsonb_build_object('title', v_item.title));
  else
    perform private.emit(v_couple, auth.uid(), 'extras_changed', 'bucket_item', v_item.id, '{}', true);
  end if;
end
$$;

create function public.delete_bucket_item(id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  delete from public.bucket_items b where b.id = delete_bucket_item.id and b.couple_id = v_couple and b.created_by = auth.uid();
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- its rows named it; without it they lead nowhere
  delete from public.feed_events f where f.couple_id = v_couple and f.subject_type = 'bucket_item' and f.subject_id = delete_bucket_item.id;
  perform private.emit(v_couple, auth.uid(), 'extras_changed', 'bucket_item', delete_bucket_item.id, '{}', true);
end
$$;

-- Everything Explore and the extras' screens show, in one read ----------------------------------------------------------

create function public.extras_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_me uuid := auth.uid();
  v_today date := private.couple_day_at(v_couple, now());
  v_week text := to_char(v_today, 'IYYY"-W"IW');
begin
  return jsonb_build_object(
    'week', v_week, 'monday', date_trunc('week', v_today)::date, 'today', v_today,
    -- this week's check-in once one of us has opened it, and the last one that opened after I last looked
    'checkin', (select private.checkin_json(c.id, v_me) from public.checkins c where c.couple_id = v_couple and c.week = v_week),
    'last_checkin', (select private.checkin_json(c.id, v_me) from public.checkins c
                     where c.couple_id = v_couple and c.week <> v_week and c.completed_at > now() - interval '14 days'
                     order by c.monday desc limit 1),
    'experiment_week', exists (select 1 from public.game_experiments e where e.couple_id = v_couple and e.status <> 'changed'
                               and e.starts_on <= v_today and e.ends_on >= date_trunc('week', v_today)::date),
    'cup', public.cup_latest(),
    'ways', (select body -> 'ways' from public.explore_content where key = 'cup'),
    'matches', public.date_idea_matches(),
    'ideas_left', (select count(*) from public.date_ideas i where i.active and (public.is_premium(v_couple) or not i.premium)
                   and not exists (select 1 from public.date_idea_votes v where v.couple_id = v_couple and v.idea_id = i.id and v.user_id = v_me)),
    'bucket', (select coalesce(jsonb_agg(jsonb_build_object('id', b.id, 'title', b.title, 'source', b.source, 'source_key', b.source_key,
                 'created_by', b.created_by, 'created_at', b.created_at, 'done_at', b.done_at, 'done_by', b.done_by)
                 order by b.created_at desc, b.id), '[]')
               from public.bucket_items b where b.couple_id = v_couple),
    -- what is in the calendar, by title: a wish we planned says so (D-228)
    'plans', (select coalesce(jsonb_agg(jsonb_build_object('title', p.title, 'at', p.starts_at) order by p.starts_at), '[]') from (
                select e.title, min(e.starts_at) as starts_at from public.events e
                where e.couple_id = v_couple and not e.auto and e.starts_at > now() - interval '1 day' and e.who = 'both'
                group by e.title order by 2 limit 200) p),
    'steps', (select body -> 'steps' from public.explore_content where key = 'repair'),
    'pause_word', (select g.pause_word from public.game_couple_prefs g where g.couple_id = v_couple));
end
$$;

-- What we've learned names each wish's prompt, so its card knows the bucket item made from it.
create function private.learned_wishes_json(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select coalesce(jsonb_agg(jsonb_build_object('id', w.round_prompt_id, 'round_id', w.round_id, 'key', p.key, 'title', w.body ->> 'self',
    'icon', w.body ->> 'icon', 'area', w.area, 'at', w.at) order by w.at desc, w.round_prompt_id), '[]')
  from private.game_shared_wishes(p_couple) w
  join public.game_round_prompts rp on rp.id = w.round_prompt_id join public.game_prompts p on p.id = rp.prompt_id
$$;
alter function public.learned_summary() rename to learned_summary_m15;
alter function public.learned_summary_m15() set schema private;
create function public.learned_summary() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_summary jsonb := private.learned_summary_m15();
begin
  if jsonb_typeof(v_summary -> 'wishes') = 'array' then
    v_summary := v_summary || jsonb_build_object('wishes', private.learned_wishes_json(private.my_couple_id()));
  end if;
  return v_summary;
end
$$;

-- Threads and pushes ---------------------------------------------------------------------------------------------------

alter table public.thread_messages drop constraint thread_messages_subject_type_check;
alter table public.thread_messages add constraint thread_messages_subject_type_check
  check (subject_type in ('question', 'ritual', 'game', 'letter', 'memory', 'checkin'));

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
    when 'checkin' then private.my_checkin_card_open(p_subject)
    else false
  end
$$;

create function private.mark_checkin_thread() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  new.payload := coalesce(new.payload, '{}'::jsonb) || coalesce(
    (select jsonb_build_object('checkin_id', k.checkin_id, 'title', k.question ->> 'reveal') from public.checkin_cards k where k.id = new.subject_id),
    '{}'::jsonb);
  return new;
end
$$;
create trigger feed_events_mark_checkin_thread before insert on public.feed_events
  for each row when (new.type = 'thread_message' and new.subject_type = 'checkin') execute function private.mark_checkin_thread();

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter',
                         'event', 'round', 'checkin', 'dates'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('checkin_done', 'notif_checkin_done_title', 'notif_checkin_done_body', 'checkin', true),
  ('date_idea_match', 'notif_date_match_title', 'notif_date_match_body', 'dates', false);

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
        when new.subject_type = 'checkin' and new.payload ? 'checkin_id'
        then 'flove://open/checkin/' || (new.payload ->> 'checkin_id') || '/' || new.subject_id::text
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    -- "ready to reveal" replaces "your turn" of the same round
    when new.type in ('game_turn', 'game_finished', 'game_nudge') then 'game:' || new.subject_id::text
    when new.type = 'date_idea_match' then 'date:' || new.subject_id::text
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
  -- M16: the idea's title, for "You both want: Pottery class"
  if new.type = 'date_idea_match' then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''));
  end if;
  -- M3 (review M13): a moved event whose answer was taken back asks for a new one
  v_body_key := case when new.type = 'event_updated' and new.payload ? 'reanswer'
    then 'notif_event_updated_reanswer_body'
    -- M16: the second of us to finish the check-in opens it
    when new.type = 'checkin_done' and new.payload ->> 'both' = 'true' then 'notif_checkin_open_body'
    else v_push.body_key end;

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
  private.seed_explore_content(text, jsonb), private.seed_date_idea(text, int, boolean, text[], text, text, boolean, text, text),
  private.checkin_json(uuid, uuid), private.check_checkin_value(text, jsonb), private.date_idea_json(public.date_ideas),
  private.date_idea_match_ids(uuid), private.cup_json(public.cup_results), private.learned_wishes_json(uuid),
  private.learned_summary_m15(), private.mark_checkin_thread()
  from public, anon, authenticated;
revoke execute on function private.is_my_checkin(uuid), private.checkin_open(uuid), private.my_checkin_card_open(uuid) from public, anon;
grant execute on function private.is_my_checkin(uuid), private.checkin_open(uuid), private.my_checkin_card_open(uuid) to authenticated;

revoke execute on function
  public.start_or_get_checkin(), public.get_checkin(uuid), public.answer_checkin(uuid, jsonb, boolean), public.mark_checkin_revealed(uuid),
  public.react_checkin(uuid, text), public.extend_experiment(uuid), public.date_idea_matches(), public.next_date_ideas(text, int),
  public.vote_date_idea(uuid, text), public.cup_latest(), public.save_cup_result(jsonb), public.add_bucket_item(text, text, text),
  public.toggle_bucket_item(uuid, boolean), public.delete_bucket_item(uuid), public.extras_state(), public.learned_summary()
  from public, anon;
grant execute on function
  public.start_or_get_checkin(), public.get_checkin(uuid), public.answer_checkin(uuid, jsonb, boolean), public.mark_checkin_revealed(uuid),
  public.react_checkin(uuid, text), public.extend_experiment(uuid), public.date_idea_matches(), public.next_date_ideas(text, int),
  public.vote_date_idea(uuid, text), public.cup_latest(), public.save_cup_result(jsonb), public.add_bucket_item(text, text, text),
  public.toggle_bucket_item(uuid, boolean), public.delete_bucket_item(uuid), public.extras_state(), public.learned_summary()
  to authenticated;

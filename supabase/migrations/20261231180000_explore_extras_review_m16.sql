-- M16 review of 2026-12-23 (docs/reviews/review-M16-2026-12-23.md): a check-in one of us finished before the week turned over
-- stays in reach (H1), its questions never change once it is there (M1), cups belong to a couple (M3), and the smaller ones.

-- M3: a cup belongs to the couple it was filled in with. Older rows go to the couple their person was in at that time.
alter table public.cup_results add column couple_id uuid references public.couples (id) on delete cascade;
update public.cup_results r set couple_id = (
  select m.couple_id from public.couple_members m
  where m.user_id = r.user_id and m.joined_at <= r.created_at and (m.left_at is null or m.left_at > r.created_at)
  order by m.joined_at desc limit 1);
drop index public.cup_results_user;
create index cup_results_couple on public.cup_results (couple_id, user_id, created_at desc);

-- L2: "One more week" asks again, and what was tried before is kept.
alter table public.game_experiments add column tried_before boolean not null default false;

-- H1: until when last week's check-in can still be finished: three days after the first of us did. Null while its week
-- runs, once it is open, and when nobody finished it. The same rule as in answer_checkin().
create function private.checkin_late_until(c public.checkins) returns timestamptz
language sql stable security definer set search_path = ''
as $$
  select max(p.done_at) + interval '3 days' from public.checkin_players p
  where p.checkin_id = c.id and c.completed_at is null
    and c.week <> to_char(private.couple_day_at(c.couple_id, now()), 'IYYY"-W"IW')
$$;

-- L2: only the newest check-in that asked about an experiment can give it one more week.
create function private.checkin_can_extend(c public.checkins) returns boolean
language sql stable security definer set search_path = ''
as $$
  select c.completed_at is not null
    and exists (select 1 from public.game_experiments e where e.id = c.experiment_id and e.status <> 'changed')
    and not exists (select 1 from public.checkins n where n.experiment_id = c.experiment_id and n.monday > c.monday)
$$;

-- Changed: `late_until`, and whether the experiment can go on from here (`extendable`, L2).
create or replace function private.checkin_json(p_checkin uuid, p_me uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object(
    'id', c.id, 'week', c.week, 'monday', c.monday, 'open', c.completed_at is not null,
    'mine_done_at', (select p.done_at from public.checkin_players p where p.checkin_id = c.id and p.user_id = p_me),
    'revealed', exists (select 1 from public.checkin_players p where p.checkin_id = c.id and p.user_id = p_me and p.revealed_at is not null),
    'partner_done_at', (select p.done_at from public.checkin_players p where p.checkin_id = c.id and p.user_id <> p_me and p.done_at is not null limit 1),
    'late_until', private.checkin_late_until(c),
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
      select jsonb_build_object('id', e.id, 'title', e.title, 'from', e.from_user_id, 'status', e.status, 'ends_on', e.ends_on,
        'extendable', private.checkin_can_extend(c))
      from public.game_experiments e where e.id = c.experiment_id) end)
  from public.checkins c where c.id = p_checkin
$$;

-- M1: the questions, the experiment's too, are fixed when the check-in is made. Answers wait on the phone until Finish, so
-- "nobody answered yet" is nothing the server can know.
create or replace function public.start_or_get_checkin() returns jsonb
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

  if not exists (select 1 from public.checkin_cards k where k.checkin_id = v_id) then
    insert into public.checkin_cards (checkin_id, question_key, position, question)
    select v_id, q ->> 'key', n, q - 'key' from jsonb_array_elements(v_content -> 'questions') with ordinality as x(q, n);
    select e.id into v_experiment from public.game_experiments e
    where e.couple_id = v_couple and e.status <> 'changed' and e.starts_on <= v_today and e.ends_on >= v_monday
    order by e.created_at desc limit 1;
    if v_experiment is not null then
      update public.checkins c set experiment_id = v_experiment where c.id = v_id;
      insert into public.checkin_cards (checkin_id, question_key, position, question)
      values (v_id, 'experiment', 99, (v_content -> 'experiment') || '{"kind": "experiment", "area": "shared_dreams"}');
    end if;
  end if;
  return private.checkin_json(v_id, auth.uid());
end
$$;

-- L2: names the check-in it was pressed in.
drop function public.extend_experiment(uuid);
create function public.extend_experiment(id uuid, checkin_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_today date := private.couple_day_at(v_couple, now());
  v_round uuid;
begin
  update public.game_experiments e set starts_on = v_today, ends_on = v_today + 6, status = 'active', status_by = null, updated_at = now(),
    tried_before = e.tried_before or e.status = 'tried'
  where e.id = extend_experiment.id and e.couple_id = v_couple and e.status <> 'changed'
    and exists (select 1 from public.checkins c where c.id = extend_experiment.checkin_id and c.couple_id = v_couple
                and c.experiment_id = e.id and private.checkin_can_extend(c))
  returning e.round_id into v_round;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  perform private.emit(v_couple, auth.uid(), 'game_changed', 'game', v_round, private.game_payload(v_round), true);
end
$$;

-- Changed: `tried_before` (L2).
create or replace function private.game_experiment_json(p_couple uuid, p_round uuid default null) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('id', e.id, 'round_id', e.round_id, 'area', e.area, 'title', e.title, 'from', e.from_user_id,
    'starts_on', e.starts_on, 'ends_on', e.ends_on, 'status', e.status, 'status_by', e.status_by, 'tried_before', e.tried_before,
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

-- M3: only cups of this couple, for the partner and for my earlier ones.
create or replace function public.cup_latest() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_partner uuid := private.partner_id(v_couple);
  v_mine public.cup_results;
  v_theirs public.cup_results;
begin
  select r.* into v_mine from public.cup_results r where r.couple_id = v_couple and r.user_id = auth.uid() order by r.created_at desc limit 1;
  select r.* into v_theirs from public.cup_results r where r.couple_id = v_couple and r.user_id = v_partner order by r.created_at desc limit 1;
  return jsonb_build_object(
    'mine', private.cup_json(v_mine),
    'partner', case when v_mine.id is not null then private.cup_json(v_theirs) end,
    'partner_done', v_theirs.id is not null,
    'earlier', (select coalesce(jsonb_agg(private.cup_json(x) order by x.created_at desc), '[]') from (
      select r.* from public.cup_results r where r.couple_id = v_couple and r.user_id = auth.uid() and r.id <> v_mine.id order by r.created_at desc limit 12) x));
end
$$;

-- M3, and L4: no cup without its content.
create or replace function public.save_cup_result(scores jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_ways jsonb := (select body -> 'ways' from public.explore_content where key = 'cup');
  v_clean jsonb;
  v_top text[];
begin
  if v_ways is null then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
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
  insert into public.cup_results (couple_id, user_id, scores, top3) values (v_couple, auth.uid(), v_clean, coalesce(v_top, '{}'));
  perform private.emit(v_couple, auth.uid(), 'extras_changed', 'cup', null, '{}', true);
  return public.cup_latest();
end
$$;

-- L3: a Same Page pick has to be shared, and takes its title from the card, like a wish and an idea.
create or replace function public.add_bucket_item(title text, source text default 'manual', source_key text default null) returns uuid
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
    -- the option is in both top threes of one finished round, and its words are the card's
    select left(o ->> 'label', 120) into v_title
    from public.game_rounds r
    join public.game_round_prompts rp on rp.round_id = r.id
    join public.game_prompts p on p.id = rp.prompt_id
    join public.game_prompt_revisions v on v.prompt_id = rp.prompt_id and v.rev = rp.rev
    cross join lateral jsonb_array_elements(v.body -> 'options') o
    where r.couple_id = v_couple and r.type_key = 'same_page' and r.status = 'complete' and v.kind = 'rank'
      and p.key = split_part(add_bucket_item.source_key, ':', 1) and o ->> 'key' = split_part(add_bucket_item.source_key, ':', 2)
      and (select count(*) from public.game_answers a where a.round_prompt_id = rp.id and a.role = 'self'
           and a.value -> 'top' ? (o ->> 'key')) = 2
    order by r.completed_at desc limit 1;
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

-- Changed: `late_checkin`.
create or replace function public.extras_state() returns jsonb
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
    -- H1: last week's, finished by one of us, while the other still can
    'late_checkin', (select private.checkin_json(c.id, v_me) from public.checkins c
                     where c.couple_id = v_couple and c.week <> v_week and private.checkin_late_until(c) > now()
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

revoke execute on function private.checkin_late_until(public.checkins), private.checkin_can_extend(public.checkins)
  from public, anon, authenticated;
revoke execute on function public.extend_experiment(uuid, uuid) from public, anon;
grant execute on function public.extend_experiment(uuid, uuid) to authenticated;

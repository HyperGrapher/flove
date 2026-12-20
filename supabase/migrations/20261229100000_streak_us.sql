-- M10: the shared streak, the Us tab's stats and the Jar's count (docs/design/02-backend.md 4.6, 07-premium.md,
-- 05-feed.md, docs/plan/M10-streak-and-us.md).
--
-- A couple day counts when BOTH active partners did a core action on it: answered a daily question (the day of its
-- set) or rated the day. Triggers record the activity. A day then gets its outcome: done (both acted), frozen (a freeze
-- was used: it keeps the streak alive and counts in it) or missed (the streak ends). Days are settled when activity
-- lands and by the cron every 15 minutes, oldest first, so the numbers never lag more than a settle behind.
-- Writes go through the functions below only; the tables have select policies and no write grants.

-- Tables -------------------------------------------------------------------------------------------------------------

create table public.couple_activity (
  couple_id uuid not null references public.couples (id) on delete cascade,
  day date not null,
  user_id uuid not null references public.profiles (id) on delete cascade,
  kinds text[] not null default '{}',
  updated_at timestamptz not null default now(),
  primary key (couple_id, day, user_id)
);

create table public.streak_days (
  couple_id uuid not null references public.couples (id) on delete cascade,
  day date not null,
  status text not null check (status in ('done', 'frozen', 'missed')),
  created_at timestamptz not null default now(),
  primary key (couple_id, day)
);

-- `milestone` is the highest milestone announced in the current run (0 after a break), so each one is announced once
-- per run. `freeze_week` is the ISO week (`2026-10`) the freezes_left pool belongs to; it refills when a new week's
-- day is settled.
create table public.couple_streaks (
  couple_id uuid primary key references public.couples (id) on delete cascade,
  current int not null default 0 check (current >= 0),
  longest int not null default 0 check (longest >= 0),
  last_day date,
  freezes_left int not null default 0 check (freezes_left between 0 and 2),
  freeze_week text,
  milestone int not null default 0,
  updated_at timestamptz not null default now()
);

-- RLS ----------------------------------------------------------------------------------------------------------------

alter table public.couple_activity enable row level security;
alter table public.streak_days enable row level security;
alter table public.couple_streaks enable row level security;

revoke all on public.couple_activity, public.streak_days, public.couple_streaks from anon, authenticated;
grant select on public.couple_activity, public.streak_days, public.couple_streaks to authenticated;

create policy couple_activity_select on public.couple_activity for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy streak_days_select on public.streak_days for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy couple_streaks_select on public.couple_streaks for select to authenticated
  using (couple_id = (select private.my_couple_id()));

-- Push types ---------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check
  check (open_target in ('home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us'));

-- The milestone pushes to both partners. `streak_freeze_used` is feed-only (no push row, so it never pushes).
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('streak_milestone', 'notif_streak_milestone_title', 'notif_streak_milestone_body', 'us', false);

-- Helpers ------------------------------------------------------------------------------------------------------------

-- The ISO week a couple day falls in: the key of the freeze pool ("2026-10").
create function private.iso_week(p_day date) returns text
language sql immutable set search_path = ''
as $$
  select to_char(p_day, 'IYYY-IW')
$$;

-- Freezes per ISO week: 1 for free couples, 2 for premium (07-premium.md).
create function private.max_freezes(p_couple uuid) returns int
language sql stable security definer set search_path = ''
as $$
  select case when public.is_premium(p_couple) then 2 else 1 end
$$;

-- How many done or frozen days run back from [p_day] without a gap. Zero when [p_day] itself is missed or unknown.
create function private.streak_run_ending(p_couple uuid, p_day date) returns int
language sql stable set search_path = ''
as $$
  with recursive run as (
    select sd.day, 1 as n
    from public.streak_days sd
    where sd.couple_id = p_couple and sd.day = p_day and sd.status in ('done', 'frozen')
    union all
    select sd.day, r.n + 1
    from run r
    join public.streak_days sd
      on sd.couple_id = p_couple and sd.day = r.day - 1 and sd.status in ('done', 'frozen')
  )
  select coalesce(max(n), 0)::int from run
$$;

-- Both active partners acted on [p_day]: true when exactly two members have activity that day.
create function private.both_acted(p_couple uuid, p_day date) returns boolean
language sql stable set search_path = ''
as $$
  select count(*) = 2
  from public.couple_activity a
  where a.couple_id = p_couple and a.day = p_day and cardinality(a.kinds) > 0
    and a.user_id in (
      select cm.user_id from public.couple_members cm where cm.couple_id = p_couple and cm.left_at is null
    )
$$;

-- Marks [p_day] done. A late answer can finish a day that was already settled as missed or frozen; a freeze that
-- comes back this way is returned to the pool of its week, if that pool is still the current one.
create function private.mark_done(p_couple uuid, p_day date) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_prev text;
begin
  select sd.status into v_prev from public.streak_days sd where sd.couple_id = p_couple and sd.day = p_day;
  if v_prev = 'done' then
    return;
  end if;
  insert into public.couple_streaks (couple_id) values (p_couple) on conflict (couple_id) do nothing;
  if v_prev = 'frozen' then
    update public.couple_streaks cs
    set freezes_left = least(cs.freezes_left + 1, private.max_freezes(p_couple))
    where cs.couple_id = p_couple and cs.freeze_week = private.iso_week(p_day);
  end if;
  insert into public.streak_days (couple_id, day, status) values (p_couple, p_day, 'done')
  on conflict (couple_id, day) do update set status = 'done';
end
$$;

-- Settles the couple: every day before today that has no outcome yet (up to 30 days back, and not before the
-- couple's first day) becomes done, frozen or missed, oldest first. Then `current`, `longest`, `last_day` and the
-- milestones are stored. Returns the number of days settled. Takes the couple row lock, so two partners' writes queue.
create function private.settle_streak(p_couple uuid, p_now timestamptz) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple public.couples;
  v_today date;
  v_day date;
  v_status text;
  v_run int;
  v_week text;
  v_cs public.couple_streaks;
  v_closed int := 0;
  v_current int;
  v_best int;
  v_tier int;
begin
  select * into v_couple from public.couples where id = p_couple for update;
  if v_couple.id is null or v_couple.status <> 'active' then
    return 0;
  end if;
  insert into public.couple_streaks (couple_id) values (p_couple) on conflict (couple_id) do nothing;
  v_today := private.couple_day_at(p_couple, p_now);

  for v_day in
    select (v_today - g)::date
    from generate_series(1, 30) as g
    where v_today - g >= private.couple_day_at(p_couple, v_couple.created_at)
      and not exists (
        select 1 from public.streak_days sd where sd.couple_id = p_couple and sd.day = v_today - g
      )
    order by 1
  loop
    if private.both_acted(p_couple, v_day) then
      v_status := 'done';
    else
      v_run := private.streak_run_ending(p_couple, v_day - 1);
      v_week := private.iso_week(v_day);
      select * into v_cs from public.couple_streaks where couple_id = p_couple;
      if v_cs.freeze_week is distinct from v_week then
        update public.couple_streaks
        set freeze_week = v_week, freezes_left = private.max_freezes(p_couple)
        where couple_id = p_couple;
        v_cs.freezes_left := private.max_freezes(p_couple);
      end if;
      if v_run > 0 and v_cs.freezes_left > 0 then
        v_status := 'frozen';
        update public.couple_streaks set freezes_left = freezes_left - 1 where couple_id = p_couple;
        perform private.emit(p_couple, null, 'streak_freeze_used', null, null,
                             jsonb_build_object('day', v_day::text));
      else
        v_status := 'missed';
      end if;
    end if;
    insert into public.streak_days (couple_id, day, status) values (p_couple, v_day, v_status)
    on conflict (couple_id, day) do nothing;
    v_closed := v_closed + 1;
  end loop;

  -- The run that counts today: today's if it is done (or frozen), else the one that ends yesterday. Today is open
  -- until both acted, so a streak does not end at the moment the day begins.
  if exists (
    select 1 from public.streak_days sd
    where sd.couple_id = p_couple and sd.day = v_today and sd.status in ('done', 'frozen')
  ) then
    v_current := private.streak_run_ending(p_couple, v_today);
  else
    v_current := private.streak_run_ending(p_couple, v_today - 1);
  end if;

  -- the best run of the last 60 days: a run that ended inside this settle is only visible in the rows
  select coalesce(max(private.streak_run_ending(p_couple, sd.day)), 0) into v_best
  from public.streak_days sd
  where sd.couple_id = p_couple and sd.status in ('done', 'frozen') and sd.day >= v_today - 60;

  select * into v_cs from public.couple_streaks where couple_id = p_couple;
  v_tier := coalesce((select max(m) from unnest(array[7, 30, 100, 365]) as m where m <= v_current), 0);
  if v_current = 0 then
    v_cs.milestone := 0;
  elsif v_tier > v_cs.milestone then
    v_cs.milestone := v_tier;
    perform private.emit(p_couple, null, 'streak_milestone', null, null, jsonb_build_object('days', v_tier));
  end if;

  update public.couple_streaks cs
  set current = v_current,
      longest = greatest(cs.longest, v_best, v_current),
      last_day = (
        select max(sd.day) from public.streak_days sd
        where sd.couple_id = p_couple and sd.status in ('done', 'frozen')
      ),
      milestone = v_cs.milestone,
      updated_at = p_now
  where cs.couple_id = p_couple;

  -- Only the last 60 days are ever read (the week strip, the day-after settle); keep the tables small.
  delete from public.streak_days where couple_id = p_couple and day < v_today - 60;
  delete from public.couple_activity where couple_id = p_couple and day < v_today - 60;
  return v_closed;
end
$$;

-- Records one partner's core action on a couple day, then settles the couple. The couple row lock makes two partners
-- answering at the same moment see each other's row (the second transaction waits, then reads the first's commit).
create function private.note_activity(
  p_couple uuid, p_day date, p_user uuid, p_kind text, p_now timestamptz default now()
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform 1 from public.couples c where c.id = p_couple for update;
  insert into public.couple_activity (couple_id, day, user_id, kinds, updated_at)
  values (p_couple, p_day, p_user, array[p_kind], p_now)
  on conflict (couple_id, day, user_id) do update
    set kinds = (
          select coalesce(array_agg(distinct k order by k), '{}'::text[])
          from unnest(public.couple_activity.kinds || excluded.kinds) as k
        ),
        updated_at = p_now;
  if private.both_acted(p_couple, p_day) then
    perform private.mark_done(p_couple, p_day);
  end if;
  perform private.settle_streak(p_couple, p_now);
end
$$;

-- Triggers: an answer counts on the day of its set; a rating on its own day.
create function private.answer_activity() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_day date;
begin
  select s.day into v_day from public.daily_sets s where s.id = new.set_id;
  perform private.note_activity(new.couple_id, v_day, new.user_id, 'answer');
  return new;
end
$$;

create trigger answers_streak_activity after insert or update on public.answers
  for each row execute function private.answer_activity();

create function private.rating_activity() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.note_activity(new.couple_id, new.day, new.user_id, 'rating');
  return new;
end
$$;

create trigger day_ratings_streak_activity after insert on public.day_ratings
  for each row execute function private.rating_activity();

-- Cron: settles every active couple (the days that ended since the last run). Returns the days settled.
create function private.close_streak_days(p_now timestamptz default now()) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
  v_total int := 0;
begin
  for c in select cp.id from public.couples cp where cp.status = 'active' order by cp.id loop
    v_total := v_total + private.settle_streak(c.id, p_now);
  end loop;
  return v_total;
end
$$;

-- Public functions ---------------------------------------------------------------------------------------------------

-- The streak for the Us tab and Home: the stored run, the week strip (7 days ending today, oldest first, status null
-- when open or unknown), today's progress and the freezes left this ISO week.
create function public.streak_state() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_today date;
  v_cs public.couple_streaks;
  v_max int;
  v_freezes int;
  v_days jsonb;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);
  v_today := private.couple_day_at(v_couple, now());
  v_max := private.max_freezes(v_couple);
  select * into v_cs from public.couple_streaks where couple_id = v_couple;
  -- a new ISO week starts with the full pool, even before the cron has settled its first day
  v_freezes := case when v_cs.freeze_week = private.iso_week(v_today)
                    then least(coalesce(v_cs.freezes_left, 0), v_max) else v_max end;

  select coalesce(jsonb_agg(jsonb_build_object('day', d.day, 'status', sd.status) order by d.day), '[]'::jsonb)
  into v_days
  from (select v_today - g as day from generate_series(6, 0, -1) as g) d
  left join public.streak_days sd on sd.couple_id = v_couple and sd.day = d.day;

  return jsonb_build_object(
    'current', coalesce(v_cs.current, 0),
    'longest', greatest(coalesce(v_cs.longest, 0), coalesce(v_cs.current, 0)),
    'freezes_left', v_freezes,
    'freezes_max', v_max,
    'days', v_days,
    'today', jsonb_build_object(
      'day', v_today,
      'me_done', exists (select 1 from public.couple_activity a
                         where a.couple_id = v_couple and a.day = v_today and a.user_id = v_me
                           and cardinality(a.kinds) > 0),
      'partner_done', exists (select 1 from public.couple_activity a
                              where a.couple_id = v_couple and a.day = v_today and a.user_id = v_partner
                                and cardinality(a.kinds) > 0),
      'done', exists (select 1 from public.streak_days sd
                      where sd.couple_id = v_couple and sd.day = v_today and sd.status = 'done')
    )
  );
end
$$;

-- Counts for the Us tab's stats: what the two of you did together (no scores, no ranking).
create function public.couple_stats() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_partner uuid;
  v_revealed int;
  v_compared int;
  v_matched int;
  v_rated int;
  v_notes int;
begin
  if v_couple is null then
    raise exception 'FLOVE:NOT_PAIRED';
  end if;
  v_partner := private.partner_id(v_couple);

  select count(*)::int into v_revealed
  from public.daily_set_items i
  join public.daily_sets s on s.id = i.set_id
  where s.couple_id = v_couple
    and exists (select 1 from public.answers a
                where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = v_me)
    and exists (select 1 from public.answers a
                where a.set_id = i.set_id and a.question_id = i.question_id and a.user_id = v_partner);

  select count(*)::int, count(*) filter (where a.choice = b.choice)::int
  into v_compared, v_matched
  from public.answers a
  join public.answers b on b.set_id = a.set_id and b.question_id = a.question_id and b.user_id = v_partner
  where a.couple_id = v_couple and a.user_id = v_me and a.choice is not null and b.choice is not null;

  select count(*)::int into v_rated
  from public.day_ratings d1
  join public.day_ratings d2 on d2.couple_id = d1.couple_id and d2.day = d1.day and d2.user_id = v_partner
  where d1.couple_id = v_couple and d1.user_id = v_me;

  select count(*)::int into v_notes from public.appreciations where couple_id = v_couple;

  return jsonb_build_object(
    'questions_revealed', v_revealed,
    'answers_compared', v_compared,
    'answers_matched', v_matched,
    'days_rated_together', v_rated,
    'notes_in_jar', v_notes
  );
end
$$;

-- Grants -------------------------------------------------------------------------------------------------------------

revoke execute on function private.iso_week(date), private.max_freezes(uuid), private.streak_run_ending(uuid, date),
  private.both_acted(uuid, date), private.mark_done(uuid, date), private.settle_streak(uuid, timestamptz),
  private.note_activity(uuid, date, uuid, text, timestamptz), private.answer_activity(), private.rating_activity(),
  private.close_streak_days(timestamptz)
  from public, anon, authenticated;

revoke execute on function public.streak_state(), public.couple_stats() from public, anon;
grant execute on function public.streak_state(), public.couple_stats() to authenticated;

-- Cron: every 15 minutes, as 02-backend.md section 7 says ----------------------------------------------------------

select cron.schedule('streak-close-days', '*/15 * * * *', $$select private.close_streak_days()$$);

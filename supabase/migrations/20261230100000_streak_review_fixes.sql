-- M10 review fixes 2026-12-20 (docs/reviews/review-M10-2026-12-20.md): H1, M1, M2, L4, L5.
-- 20261229100000_streak_us.sql is already deployed; everything here replaces its functions.
--
-- H1  The run is stored: `couple_streaks.run_start` is the first day of the current run, so `current` is
--     `day - run_start + 1` and `streak_days` is no longer trimmed (it kept the count from passing 61 days).
-- M1  A milestone belongs to a run: `milestone_run_start` is the run it was announced for. A late answer that
--     repairs a broken day keeps the run (and so its milestone); only a later run starts again at 0.
-- M2  The cron only settles couples that have an open day, one by one, and one failing couple does not stop the rest.
-- L4  freezes_left is clamped to the couple's maximum when it settles (a couple that lost premium mid-week).
-- L5  Only a new answer counts as activity; editing one does not settle again.

alter table public.couple_streaks add column run_start date;
alter table public.couple_streaks add column milestone_run_start date;

-- Couples that already have a streak: its run ends on their last done or frozen day.
update public.couple_streaks
set run_start = last_day - current + 1,
    milestone_run_start = case when milestone > 0 then last_day - current + 1 end
where current > 0 and last_day is not null;

-- A late answer that turns a missed day into done reopens the run: the next settle recomputes it once.
create or replace function private.mark_done(p_couple uuid, p_day date) returns void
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
  elsif v_prev = 'missed' then
    update public.couple_streaks cs set run_start = null where cs.couple_id = p_couple;
  end if;
  insert into public.streak_days (couple_id, day, status) values (p_couple, p_day, 'done')
  on conflict (couple_id, day) do update set status = 'done';
end
$$;

-- True when the couple has a couple day (up to 30 back, not before its first day) without an outcome: the cheap test
-- the cron runs before it takes any lock.
create function private.streak_open(p_couple uuid, p_now timestamptz) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (
    select 1
    from public.couples c,
         generate_series(1, 30) as g
    where c.id = p_couple and c.status = 'active'
      and private.couple_day_at(p_couple, p_now) - g >= private.couple_day_at(p_couple, c.created_at)
      and not exists (
        select 1 from public.streak_days sd
        where sd.couple_id = p_couple and sd.day = private.couple_day_at(p_couple, p_now) - g
      )
  )
$$;

create or replace function private.settle_streak(p_couple uuid, p_now timestamptz) returns integer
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
  v_max int;
  v_closed int := 0;
  v_current int := 0;
  v_best int := 0;
  v_run_start date;
  v_end date;
  v_tier int;
  v_milestone int;
  v_ms_start date;
begin
  select * into v_couple from public.couples where id = p_couple for update;
  if v_couple.id is null or v_couple.status <> 'active' then
    return 0;
  end if;
  insert into public.couple_streaks (couple_id) values (p_couple) on conflict (couple_id) do nothing;
  v_today := private.couple_day_at(p_couple, p_now);
  v_max := private.max_freezes(p_couple);
  select * into v_cs from public.couple_streaks where couple_id = p_couple;
  v_run_start := v_cs.run_start;

  for v_day in
    select (v_today - g)::date
    from generate_series(1, 30) as g
    where v_today - g >= private.couple_day_at(p_couple, v_couple.created_at)
      and not exists (
        select 1 from public.streak_days sd where sd.couple_id = p_couple and sd.day = v_today - g
      )
    order by 1
  loop
    v_run := private.streak_run_ending(p_couple, v_day - 1);
    if private.both_acted(p_couple, v_day) then
      v_status := 'done';
    else
      v_week := private.iso_week(v_day);
      select * into v_cs from public.couple_streaks where couple_id = p_couple;
      if v_cs.freeze_week is distinct from v_week then
        update public.couple_streaks
        set freeze_week = v_week, freezes_left = v_max
        where couple_id = p_couple;
        v_cs.freezes_left := v_max;
      elsif v_cs.freezes_left > v_max then
        -- L4: a couple that lost premium mid-week has no more than the free pool left
        update public.couple_streaks set freezes_left = v_max where couple_id = p_couple;
        v_cs.freezes_left := v_max;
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
    if v_status = 'missed' then
      v_run_start := null;
    else
      v_run_start := v_day - v_run;
      v_best := greatest(v_best, v_run + 1);
    end if;
    v_closed := v_closed + 1;
  end loop;

  -- The run that counts today: today's if it is done (or frozen), else the one that ends yesterday. Today is open
  -- until both acted, so a streak does not end at the moment the day begins.
  if exists (
    select 1 from public.streak_days sd
    where sd.couple_id = p_couple and sd.day = v_today and sd.status in ('done', 'frozen')
  ) then
    v_end := v_today;
  else
    v_end := v_today - 1;
  end if;
  if exists (
    select 1 from public.streak_days sd
    where sd.couple_id = p_couple and sd.day = v_end and sd.status in ('done', 'frozen')
  ) then
    if v_run_start is null or v_run_start > v_end then
      -- the run was reopened (a late answer) or is new: walk the rows once
      v_current := private.streak_run_ending(p_couple, v_end);
      v_run_start := v_end - v_current + 1;
    else
      v_current := v_end - v_run_start + 1;
    end if;
  else
    v_current := 0;
    v_run_start := null;
  end if;

  select * into v_cs from public.couple_streaks where couple_id = p_couple;
  v_milestone := v_cs.milestone;
  v_ms_start := v_cs.milestone_run_start;
  if v_current > 0 then
    -- M1: only a later run starts the milestones again; a repaired run keeps the one it announced
    if v_ms_start is null or v_run_start > v_ms_start then
      v_milestone := 0;
      v_ms_start := null;
    end if;
    v_tier := coalesce((select max(m) from unnest(array[7, 30, 100, 365]) as m where m <= v_current), 0);
    if v_tier > v_milestone then
      v_milestone := v_tier;
      v_ms_start := v_run_start;
      perform private.emit(p_couple, null, 'streak_milestone', null, null, jsonb_build_object('days', v_tier));
    end if;
  end if;

  update public.couple_streaks cs
  set current = v_current,
      longest = greatest(cs.longest, v_best, v_current),
      run_start = v_run_start,
      last_day = (
        select max(sd.day) from public.streak_days sd
        where sd.couple_id = p_couple and sd.status in ('done', 'frozen')
      ),
      milestone = v_milestone,
      milestone_run_start = v_ms_start,
      updated_at = p_now
  where cs.couple_id = p_couple;

  -- streak_days stays whole (one row a day: the run is read from it); only the raw activity is trimmed.
  delete from public.couple_activity where couple_id = p_couple and day < v_today - 60;
  return v_closed;
end
$$;

-- L5: an answer counts when it is first given.
drop trigger answers_streak_activity on public.answers;
create trigger answers_streak_activity after insert on public.answers
  for each row execute function private.answer_activity();

-- M2: only couples with an open day, each in its own sub-transaction.
create or replace function private.close_streak_days(p_now timestamptz default now()) returns integer
language plpgsql security definer set search_path = ''
as $$
declare
  c record;
  v_total int := 0;
begin
  for c in
    select cp.id from public.couples cp
    where cp.status = 'active' and private.streak_open(cp.id, p_now)
    order by cp.id
  loop
    begin
      v_total := v_total + private.settle_streak(c.id, p_now);
    exception when others then
      raise warning 'close_streak_days: couple % failed: %', c.id, sqlerrm;
    end;
  end loop;
  return v_total;
end
$$;

revoke execute on function private.streak_open(uuid, timestamptz) from public, anon, authenticated;

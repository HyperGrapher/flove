-- M10: the shared streak (docs/design/02-backend.md 4.6, docs/plan/M10-streak-and-us.md).
-- Most cases settle fixed dates through private.settle_streak(couple, instant), so they do not depend on today.
-- The live case rates with the real clock, the way the app does.
begin;
select plan(42);

-- Helper: a list of days for a list of users, recorded as core activity (what the triggers write).
create function pg_temp.act(p_couple uuid, p_days date[], p_users uuid[]) returns void
language sql as $$
  insert into public.couple_activity (couple_id, day, user_id, kinds)
  select p_couple, d, u, array['rating'] from unnest(p_days) d, unnest(p_users) u
  on conflict (couple_id, day, user_id) do nothing;
$$;

-- A: a run of two done days, a freeze keeps it alive, the next day with no freeze ends it -----------------------------
select tests.create_user('streak-a1@example.test', 'Ada') as a1 \gset
select tests.create_user('streak-a2@example.test', 'Ben') as a2 \gset
select tests.make_couple(:'a1', :'a2') as ca \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'ca';
select pg_temp.act(:'ca', array['2026-03-02', '2026-03-03']::date[], array[:'a1', :'a2']::uuid[]);
select private.settle_streak(:'ca', '2026-03-06 12:00+00');

select is((select status from public.streak_days where couple_id = :'ca' and day = '2026-03-02'), 'done',
  'A: both acted on the Monday, so it is done');
select is((select status from public.streak_days where couple_id = :'ca' and day = '2026-03-03'), 'done',
  'A: both acted on the Tuesday, so it is done');
select is((select status from public.streak_days where couple_id = :'ca' and day = '2026-03-04'), 'frozen',
  'A: nobody acted on Wednesday, the free freeze keeps the streak');
select is((select status from public.streak_days where couple_id = :'ca' and day = '2026-03-05'), 'missed',
  'A: with no freeze left, Thursday ends the streak');
select is((select current from public.couple_streaks where couple_id = :'ca'), 0,
  'A: the streak is back at zero after the missed day');
select is((select longest from public.couple_streaks where couple_id = :'ca'), 3,
  'A: the longest run was three days (two done and one frozen)');
select is((select freezes_left from public.couple_streaks where couple_id = :'ca'), 0,
  'A: the one freeze of ISO week 2026-10 is used');
select is((select count(*)::int from public.feed_events where couple_id = :'ca' and type = 'streak_freeze_used'), 1,
  'A: the freeze use is in the feed once');
select is(private.max_freezes(:'ca'), 1, 'A: a free couple gets one freeze a week');

-- G: freezes refill for each ISO week ----------------------------------------------------------------------------------
select tests.create_user('streak-g1@example.test', 'Gia') as g1 \gset
select tests.create_user('streak-g2@example.test', 'Gus') as g2 \gset
select tests.make_couple(:'g1', :'g2') as cg \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cg';
select pg_temp.act(:'cg', array['2026-03-02', '2026-03-09']::date[], array[:'g1', :'g2']::uuid[]);
select private.settle_streak(:'cg', '2026-03-11 12:00+00');

select is((select status from public.streak_days where couple_id = :'cg' and day = '2026-03-03'), 'frozen',
  'G: the first freeze of week 2026-10 is used on Tuesday');
select is((select status from public.streak_days where couple_id = :'cg' and day = '2026-03-04'), 'missed',
  'G: the second missed day in the same week has no freeze left');
select is((select status from public.streak_days where couple_id = :'cg' and day = '2026-03-10'), 'frozen',
  'G: the next Tuesday uses the pool that Monday 2026-03-09 refilled');
select is((select freeze_week from public.couple_streaks where couple_id = :'cg'), '2026-11',
  'G: the freeze pool now belongs to ISO week 2026-11');
select is((select current from public.couple_streaks where couple_id = :'cg'), 2,
  'G: the streak counts the done Monday and the frozen Tuesday');

-- P: premium couples get two freezes a week ----------------------------------------------------------------------------
select tests.create_user('streak-p1@example.test', 'Pia') as p1 \gset
select tests.create_user('streak-p2@example.test', 'Pol') as p2 \gset
select tests.make_couple(:'p1', :'p2') as cp \gset
update public.couples set created_at = '2026-01-01 00:00+00', premium_source = 'test' where id = :'cp';
select pg_temp.act(:'cp', array['2026-03-02']::date[], array[:'p1', :'p2']::uuid[]);
select private.settle_streak(:'cp', '2026-03-06 12:00+00');

select is((select status from public.streak_days where couple_id = :'cp' and day = '2026-03-03'), 'frozen',
  'P: the first of two freezes covers Tuesday');
select is((select status from public.streak_days where couple_id = :'cp' and day = '2026-03-04'), 'frozen',
  'P: the second freeze covers Wednesday');
select is((select status from public.streak_days where couple_id = :'cp' and day = '2026-03-05'), 'missed',
  'P: a third missed day in the week ends the streak');
select is((select freezes_left from public.couple_streaks where couple_id = :'cp'), 0,
  'P: both freezes of the week are used');
select is(private.max_freezes(:'cp'), 2, 'P: a premium couple gets two freezes a week');

-- H: a late answer finishes a frozen day and gives its freeze back ---------------------------------------------------
select tests.create_user('streak-h1@example.test', 'Hal') as h1 \gset
select tests.create_user('streak-h2@example.test', 'Hana') as h2 \gset
select tests.make_couple(:'h1', :'h2') as ch \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'ch';
select pg_temp.act(:'ch', array['2026-03-02']::date[], array[:'h1', :'h2']::uuid[]);
select private.settle_streak(:'ch', '2026-03-04 12:00+00');
select is((select status from public.streak_days where couple_id = :'ch' and day = '2026-03-03'), 'frozen',
  'H: Tuesday without activity is frozen before the late answers');
select private.note_activity(:'ch', '2026-03-03', :'h1', 'answer', '2026-03-04 10:00+00');
select private.note_activity(:'ch', '2026-03-03', :'h2', 'answer', '2026-03-04 10:05+00');
select is((select status from public.streak_days where couple_id = :'ch' and day = '2026-03-03'), 'done',
  'H: both late answers make Tuesday done');
select is((select freezes_left from public.couple_streaks where couple_id = :'ch'), 1,
  'H: the freeze that Tuesday used comes back to the pool of its week');
select is((select current from public.couple_streaks where couple_id = :'ch'), 2,
  'H: the streak now counts Monday and Tuesday');

-- M: milestones are announced once per run, at 7 and at 30 -----------------------------------------------------------
select tests.create_user('streak-m1@example.test', 'Mo') as m1 \gset
select tests.create_user('streak-m2@example.test', 'Mia') as m2 \gset
select tests.make_couple(:'m1', :'m2') as cm \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cm';
select set_config('streak.cm', :'cm', false), set_config('streak.m1', :'m1', false), set_config('streak.m2', :'m2', false);
do $$
declare
  d date;
begin
  -- one day at a time, settled the next morning, the way the cron and the triggers do it
  for d in select generate_series('2026-03-02'::date, '2026-03-31'::date, interval '1 day')::date loop
    insert into public.couple_activity (couple_id, day, user_id, kinds)
    select current_setting('streak.cm')::uuid, d, u, array['rating']
    from unnest(array[current_setting('streak.m1'), current_setting('streak.m2')]::uuid[]) u
    on conflict (couple_id, day, user_id) do nothing;
    perform private.settle_streak(current_setting('streak.cm')::uuid, (d + 1)::timestamptz + interval '12 hours');
  end loop;
end
$$;
select is((select count(*)::int from public.feed_events where couple_id = :'cm' and type = 'streak_milestone'), 2,
  'M: two milestones over thirty days, each announced once');
select is((select array_agg((payload ->> 'days')::int order by (payload ->> 'days')::int)
           from public.feed_events where couple_id = :'cm' and type = 'streak_milestone'), array[7, 30],
  'M: the milestones are 7 and 30 days');
select is((select current from public.couple_streaks where couple_id = :'cm'), 30,
  'M: the run of thirty days is stored as current');

-- D: the couple day decides when a day closes (Berlin, day starts at 04:00) -----------------------------------------
select tests.create_user('streak-d1@example.test', 'Dora') as d1 \gset
select tests.create_user('streak-d2@example.test', 'Dan') as d2 \gset
select tests.make_couple(:'d1', :'d2', 'Europe/Berlin', 240) as cd \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cd';
select pg_temp.act(:'cd', array['2026-03-01']::date[], array[:'d1', :'d2']::uuid[]);
select private.settle_streak(:'cd', '2026-03-03 02:59:00+00');
select is(private.couple_day_at(:'cd', '2026-03-03 02:59:00+00'), '2026-03-02'::date,
  'D: at 03:59 in Berlin the couple day is still the Monday before the 04:00 start');
select is((select count(*)::int from public.streak_days where couple_id = :'cd' and day = '2026-03-02'), 0,
  'D: the open couple day is not settled before its end');
select private.settle_streak(:'cd', '2026-03-03 03:01:00+00');
select is((select status from public.streak_days where couple_id = :'cd' and day = '2026-03-02'), 'frozen',
  'D: the day closes at 04:00 Berlin time and is frozen, the streak started on Sunday');

-- L: the live path, the way the app writes it (today's real couple day) ----------------------------------------------
select tests.create_user('streak-l1@example.test', 'Lea') as l1 \gset
select tests.create_user('streak-l2@example.test', 'Lou') as l2 \gset
select tests.create_user('streak-x@example.test', 'Xia') as x \gset
select tests.make_couple(:'l1', :'l2') as cl \gset

select tests.authenticate_as(:'l1');
select public.rate_day(4, 'Live line', null);
select is((public.streak_state() -> 'today' ->> 'me_done')::boolean, true,
  'L: my rating today counts as my part of the day');
select is((public.streak_state() -> 'today' ->> 'partner_done')::boolean, false,
  'L: the partner has not acted yet');
select is((public.streak_state() ->> 'current')::int, 0, 'L: one of two is not a streak yet');
select tests.clear_auth();

select tests.authenticate_as(:'l2');
select public.rate_day(3, null, null);
select is((public.streak_state() ->> 'current')::int, 1, 'L: both rated today, so the streak is one day');
select is((public.streak_state() -> 'today' ->> 'done')::boolean, true, 'L: today is done');
select is(public.streak_state() -> 'days' -> 6 ->> 'status', 'done', 'L: the strip shows today as done');
select is((public.streak_state() ->> 'freezes_left')::int, 1, 'L: a free couple has one freeze this week');
select is((public.couple_stats() ->> 'days_rated_together')::int, 1, 'L: one day rated together');
select tests.clear_auth();

-- Access: partners only, and anonymous callers get nothing -------------------------------------------------------------
select tests.authenticate_as(:'x');
select is((select count(*)::int from public.couple_streaks where couple_id = :'ca'), 0,
  'RLS: a user outside the couple reads none of its streak rows');
select throws_ok($$select public.streak_state()$$, 'P0001', 'FLOVE:NOT_PAIRED',
  'streak_state refuses a user without a couple');
select tests.clear_auth();
select tests.authenticate_anon();
select throws_ok($$select public.streak_state()$$, '42501', null, 'streak_state is not callable anonymously');
select tests.clear_auth();

-- Cron ---------------------------------------------------------------------------------------------------------------
select is((select count(*)::int from cron.job where jobname = 'streak-close-days'), 1,
  'the streak-close-days job is scheduled every 15 minutes');
select is((select schedule from cron.job where jobname = 'streak-close-days'), '*/15 * * * *',
  'and it runs every 15 minutes');

select * from finish();
rollback;

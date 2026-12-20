-- M10 review 2026-12-20: H1 (a long run), M1 (a repaired run keeps its milestone), M2 (the cron), L4, L5.
begin;
select plan(22);

-- H1: a run of 120 days is stored as 120, with each milestone once ----------------------------------------------------
select tests.create_user('sr-h1@example.test', 'Hal') as h1 \gset
select tests.create_user('sr-h2@example.test', 'Hana') as h2 \gset
select tests.make_couple(:'h1', :'h2') as ch \gset
update public.couples set created_at = '2025-01-01 00:00+00' where id = :'ch';
select set_config('sr.ch', :'ch', false), set_config('sr.h1', :'h1', false), set_config('sr.h2', :'h2', false);
do $$
declare
  d date;
begin
  for d in select generate_series('2026-01-01'::date, '2026-04-30'::date, interval '1 day')::date loop
    insert into public.couple_activity (couple_id, day, user_id, kinds)
    select current_setting('sr.ch')::uuid, d, u, array['rating']
    from unnest(array[current_setting('sr.h1'), current_setting('sr.h2')]::uuid[]) u;
    perform private.settle_streak(current_setting('sr.ch')::uuid, (d + 1)::timestamptz + interval '12 hours');
  end loop;
end
$$;
select is((select current from public.couple_streaks where couple_id = :'ch'), 120,
  'H1: a run of 120 days is stored as 120, not capped at 61');
select is((select longest from public.couple_streaks where couple_id = :'ch'), 120, 'H1: the longest run is 120');
select is((select array_agg((payload ->> 'days')::int order by (payload ->> 'days')::int)
           from public.feed_events where couple_id = :'ch' and type = 'streak_milestone'), array[7, 30, 100],
  'H1: the milestones 7, 30 and 100 are each announced once');
select is((select run_start from public.couple_streaks where couple_id = :'ch'), '2026-01-01'::date,
  'H1: the run started on the first day');
select ok((select count(*) from public.streak_days where couple_id = :'ch') >= 120,
  'H1: streak_days is not trimmed to 60 days');

-- H1: 366 days fire 365 once ---------------------------------------------------------------------------------------------
select tests.create_user('sr-y1@example.test', 'Yan') as y1 \gset
select tests.create_user('sr-y2@example.test', 'Yara') as y2 \gset
select tests.make_couple(:'y1', :'y2') as cy \gset
update public.couples set created_at = '2025-01-01 00:00+00' where id = :'cy';
select set_config('sr.cy', :'cy', false), set_config('sr.y1', :'y1', false), set_config('sr.y2', :'y2', false);
do $$
declare
  d date;
begin
  for d in select generate_series('2026-01-01'::date, '2027-01-01'::date, interval '1 day')::date loop
    insert into public.couple_activity (couple_id, day, user_id, kinds)
    select current_setting('sr.cy')::uuid, d, u, array['rating']
    from unnest(array[current_setting('sr.y1'), current_setting('sr.y2')]::uuid[]) u;
    perform private.settle_streak(current_setting('sr.cy')::uuid, (d + 1)::timestamptz + interval '12 hours');
  end loop;
end
$$;
select is((select current from public.couple_streaks where couple_id = :'cy'), 366, 'H1: a run of 366 days is stored as 366');
select is((select count(*)::int from public.feed_events
           where couple_id = :'cy' and type = 'streak_milestone' and (payload ->> 'days')::int = 365), 1,
  'H1: the 365 milestone fires once');

-- M1: a late answer that repairs yesterday does not announce the milestone again --------------------------------------
select tests.create_user('sr-m1@example.test', 'Mo') as m1 \gset
select tests.create_user('sr-m2@example.test', 'Mia') as m2 \gset
select tests.make_couple(:'m1', :'m2') as cm \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cm';
insert into public.couple_activity (couple_id, day, user_id, kinds)
select :'cm', d::date, u, array['rating']
from generate_series('2026-02-14'::date, '2026-03-05'::date, interval '1 day') d, unnest(array[:'m1', :'m2']::uuid[]) u;
select private.settle_streak(:'cm', '2026-03-06 12:00+00');
select is((select current from public.couple_streaks where couple_id = :'cm'), 20, 'M1: a run of 20 days');
select is((select count(*)::int from public.feed_events where couple_id = :'cm' and type = 'streak_milestone'), 1,
  'M1: the 7 day milestone was announced');
-- Friday 2026-03-06 passes without a freeze left and is missed
update public.couple_streaks set freezes_left = 0, freeze_week = private.iso_week('2026-03-06') where couple_id = :'cm';
select private.settle_streak(:'cm', '2026-03-07 12:00+00');
select is((select status from public.streak_days where couple_id = :'cm' and day = '2026-03-06'), 'missed',
  'M1: Friday is missed');
select is((select current from public.couple_streaks where couple_id = :'cm'), 0, 'M1: the streak is broken');
select private.note_activity(:'cm', '2026-03-06', :'m1', 'answer', '2026-03-07 13:00+00');
select private.note_activity(:'cm', '2026-03-06', :'m2', 'answer', '2026-03-07 13:05+00');
select is((select status from public.streak_days where couple_id = :'cm' and day = '2026-03-06'), 'done',
  'M1: the late answers make Friday done');
select is((select current from public.couple_streaks where couple_id = :'cm'), 21, 'M1: the run is back at 21 days');
select is((select count(*)::int from public.feed_events where couple_id = :'cm' and type = 'streak_milestone'), 1,
  'M1: no second milestone event for the repaired run');

-- M2: the cron skips settled couples and survives a failing one --------------------------------------------------------
select private.close_streak_days('2026-03-07 12:00+00');
select is(private.close_streak_days('2026-03-07 12:00+00'), 0, 'M2: a second run at the same instant settles nothing');
select is((select updated_at from public.couple_streaks where couple_id = :'cm'), '2026-03-07 13:05+00'::timestamptz,
  'M2: and leaves updated_at of a settled couple alone');
select is(private.streak_open(:'cm', '2026-03-07 12:00+00'), false, 'M2: streak_open is false when nothing is open');
select is(private.streak_open(:'cm', '2026-03-09 12:00+00'), true, 'M2: and true once a day has ended');
-- a couple whose settle raises does not stop the next one
select tests.create_user('sr-f1@example.test', 'Fay') as f1 \gset
select tests.create_user('sr-f2@example.test', 'Fox') as f2 \gset
select tests.make_couple(:'f1', :'f2') as cf \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cf';
create function pg_temp.boom() returns trigger language plpgsql as $$ begin raise exception 'boom'; end $$;
select set_config('sr.cf', :'cf', false);
create trigger boom before insert on public.streak_days for each row
  when (new.couple_id = current_setting('sr.cf')::uuid) execute function pg_temp.boom();
select lives_ok($$select private.close_streak_days('2026-03-20 12:00+00')$$, 'M2: one failing couple does not abort the run');
select ok((select count(*) from public.streak_days where couple_id = :'cm' and day = '2026-03-19') = 1,
  'M2: the next couple was still settled');
drop trigger boom on public.streak_days;

-- L4: a couple that lost premium mid-week has no more than the free freeze left -----------------------------------------
select tests.create_user('sr-p1@example.test', 'Pia') as p1 \gset
select tests.create_user('sr-p2@example.test', 'Pol') as p2 \gset
select tests.make_couple(:'p1', :'p2') as cp \gset
update public.couples set created_at = '2026-01-01 00:00+00' where id = :'cp';
insert into public.couple_activity (couple_id, day, user_id, kinds)
select :'cp', '2026-03-02', u, array['rating'] from unnest(array[:'p1', :'p2']::uuid[]) u;
insert into public.couple_streaks (couple_id, freeze_week, freezes_left) values (:'cp', '2026-10', 2);
select private.settle_streak(:'cp', '2026-03-06 12:00+00');
select is((select count(*)::int from public.streak_days where couple_id = :'cp' and status = 'frozen'), 1,
  'L4: a free couple with a stale pool of two uses one freeze, not two');

-- L5: editing an answer does not count as activity again (the trigger is insert only) ----------------------------------
select is((select tgtype & 16 from pg_trigger where tgname = 'answers_streak_activity'), 0,
  'L5: the answers trigger does not fire on update');

select * from finish();
rollback;

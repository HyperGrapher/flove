-- M07 review fixes 2026-12-17 (migration 20261223100000): H1, M3, M5, L1, L8, L10.
begin;
select plan(18);

select tests.create_user('rev-a@example.test', 'Ada') as a \gset
select tests.create_user('rev-b@example.test', 'Ben') as b \gset
select tests.create_user('rev-c@example.test', 'Cem') as c \gset
select tests.create_user('rev-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as cpl2 \gset

-- H1: a row is posted at most six times, then the retry job leaves it alone ------------------------------------------
select gen_random_uuid() as h1 \gset
insert into public.notification_outbox (id, user_id, kind, title_key, body_key, dedupe_key, status, created_at)
values (:'h1', :'b', 'test', 'notif_test_title', 'notif_test_body', 'h1:' || :'h1', 'pending', now() - interval '2 minutes');
do $$ begin for i in 1..8 loop perform private.push_retry(); end loop; end $$;
select is((select posts from public.notification_outbox where id = :'h1'), 6,
          'a row that is never claimed is posted six times and then not again');
select is((select status from public.notification_outbox where id = :'h1'), 'pending',
          'it stays pending until it expires');

-- H1: rows expire after six hours and are never sent late
update public.notification_outbox set created_at = now() - interval '7 hours' where id = :'h1';
select lives_ok('select private.push_retry()', 'the retry job runs on an expired row');
select is((select status || ':' || last_error from public.notification_outbox where id = :'h1'), 'skipped:EXPIRED',
          'an old row ends skipped with EXPIRED');

-- H1: a claim that stalled counts as one failed try and gives up after the last backoff step
select gen_random_uuid() as stuck4 \gset
select gen_random_uuid() as stuck5 \gset
insert into public.notification_outbox (id, user_id, kind, title_key, body_key, dedupe_key, status, attempts, updated_at)
values (:'stuck4', :'b', 'test', 'notif_test_title', 'notif_test_body', 'stuck4:' || :'stuck4', 'sending', 4,
        now() - interval '10 minutes'),
       (:'stuck5', :'b', 'test', 'notif_test_title', 'notif_test_body', 'stuck5:' || :'stuck5', 'sending', 5,
        now() - interval '10 minutes');
select private.push_retry();
select is((select status || ':' || attempts::text from public.notification_outbox where id = :'stuck4'), 'failed:5',
          'a stalled claim becomes failed with one more attempt');
select isnt((select next_attempt_at from public.notification_outbox where id = :'stuck4'), null,
            'and is due again after the backoff');
select is((select next_attempt_at is null and attempts = 6 from public.notification_outbox where id = :'stuck5'), true,
          'a stalled claim after the last step gives up (no next attempt)');

-- M3: thread messages open the question's screen, other subjects open Home -----------------------------------------
select gen_random_uuid() as q1 \gset
select private.emit(:'cpl', :'a', 'thread_message', 'question', :'q1', '{}'::jsonb) as ev_q \gset
select private.emit(:'cpl', :'a', 'thread_message', 'ritual', gen_random_uuid(), '{}'::jsonb) as ev_r \gset
select is((select open_link from public.notification_outbox where user_id = :'b' and feed_event_id = :'ev_q'),
          'flove://open/question/' || :'q1', 'a question thread message opens that question');
select is((select open_link from public.notification_outbox where user_id = :'b' and feed_event_id = :'ev_r'),
          'flove://open/home', 'a ritual thread message opens Home until rituals have a screen');

-- L8: the feed cascade has an index on the outbox ----------------------------------------------------------------
select is((select count(*)::int from pg_indexes where schemaname = 'public'
           and indexname = 'notification_outbox_feed_event_idx'), 1, 'the outbox has an index on feed_event_id');

-- M5: one broken couple does not stop the other couple's set and "New questions are here" -------------------------
update public.couples set day_start = ((
  extract(hour from now() at time zone 'UTC')::int * 60 + extract(minute from now() at time zone 'UTC')::int + 1435
) % 1440), timezone = 'UTC'
where id in (:'cpl', :'cpl2');
select set_config('test.broken_couple', :'cpl', true);
create function tests.fail_new_day_for_broken_couple() returns trigger language plpgsql as $$
begin
  if new.type = 'new_day' and new.couple_id = current_setting('test.broken_couple', true)::uuid then
    raise exception 'broken couple';
  end if;
  return new;
end
$$;
create trigger fail_new_day before insert on public.feed_events
  for each row execute function tests.fail_new_day_for_broken_couple();

select lives_ok('select private.daily_new_day_tick()', 'the daily tick runs even when one couple fails');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl2' and type = 'new_day'), 1,
          'the healthy couple gets its new_day event');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'new_day'), 0,
          'the broken couple gets none, and the failure does not reach the others');
drop trigger fail_new_day on public.feed_events;

-- L1: one test push per 10 seconds ---------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select lives_ok('select public.send_test_push()', 'the first test push goes out');
select throws_ok('select public.send_test_push()', 'P0001', 'FLOVE:RATE_LIMITED',
                 'a second one within 10 seconds is refused');
select tests.clear_auth();

-- L10: the dev "New questions are here" button ---------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok('select public.dev_new_day_now()', 'P0001', 'FLOVE:FORBIDDEN',
                 'a person who is not a tester cannot use it');
select tests.clear_auth();
update public.profiles set is_tester = true where id = :'a';
select tests.authenticate_as(:'a');
select is((select public.dev_new_day_now() ->> 'emitted'), 'true', 'a tester emits today''s new_day push');
select is((select public.dev_new_day_now() ->> 'emitted'), 'false', 'a second press today emits nothing (one per day)');
select tests.clear_auth();

select * from finish();
rollback;

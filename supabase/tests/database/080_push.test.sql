-- M07: push outbox, tokens, preferences, test push, scheduled jobs (docs/plan/M07-push-notifications.md).
begin;
select plan(53);

select tests.create_user('push-a@example.test', 'Ada') as a \gset
select tests.create_user('push-b@example.test', 'Ben') as b \gset
select tests.create_user('push-c@example.test', 'Cem') as c \gset
select tests.create_user('push-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset

-- The current minute of the day in UTC (profiles default to UTC), for the quiet-hours windows.
select (extract(hour from now() at time zone 'UTC')::int * 60 + extract(minute from now() at time zone 'UTC')::int) as now_min \gset
select ((:now_min + 1440 - 30) % 1440) as quiet_start_on, ((:now_min + 30) % 1440) as quiet_end_on,
       ((:now_min + 60) % 1440) as quiet_start_off, ((:now_min + 120) % 1440) as quiet_end_off \gset
select gen_random_uuid() as subj1, gen_random_uuid() as subj2, gen_random_uuid() as subj3 \gset

-- Outbox rules: who gets a row, what it says ------------------------------------------------------------------------
select private.emit(:'cpl', :'a', 'question_answered', 'question', :'subj1', '{}'::jsonb) as ev1 \gset

select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'question_answered'),
          1, 'the partner gets one question_answered row');
select is((select count(*)::int from public.notification_outbox where user_id = :'a'), 0,
          'the actor is never notified of their own event');
select is((select title_key from public.notification_outbox where user_id = :'b'), 'notif_question_answered_title',
          'the title is a key, not text');
select is((select body_key from public.notification_outbox where user_id = :'b'), 'notif_question_answered_body',
          'and so is the body');
select is((select body_args ->> 'name' from public.notification_outbox where user_id = :'b'), 'Ada',
          'the actor name travels as an argument');
select is((select open_link from public.notification_outbox where user_id = :'b'),
          'flove://open/question/' || :'subj1', 'tapping opens that question');
select is((select status from public.notification_outbox where user_id = :'b'), 'pending', 'queued for sending');
select is((select silent from public.notification_outbox where user_id = :'b'), false,
          'not silent outside quiet hours');

select private.emit(:'cpl', :'b', 'question_answered', 'question', :'subj2', '{}'::jsonb);
select private.emit(:'cpl', :'b', 'question_answered', 'question', :'subj2', '{}'::jsonb);
select is((select count(*)::int from public.notification_outbox where user_id = :'a' and kind = 'question_answered'),
          1, 'a second answer on the same couple day does not push again');

select private.emit(:'cpl', :'a', 'appreciation_hearted', 'appreciation', null, '{}'::jsonb);
select is((select count(*)::int from public.notification_outbox where kind = 'appreciation_hearted'), 0,
          'a type that does not push writes no row');

select private.emit(:'cpl', :'a', 'thread_message', 'question', :'subj3', '{}'::jsonb);
select is((select collapse_key from public.notification_outbox where user_id = :'b' and kind = 'thread_message'),
          'thread:' || :'subj3', 'thread messages collapse per subject');
select is((select open_link from public.notification_outbox where user_id = :'b' and kind = 'thread_message'),
          'flove://open/question/' || :'subj3', 'a thread message opens its question');

-- Preferences ---------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'b');
select public.set_notification_prefs('{"questions_completed": false}'::jsonb, null, null, null);
select tests.clear_auth();
select private.emit(:'cpl', :'a', 'questions_completed', 'question', null, '{}'::jsonb);
select is((select status from public.notification_outbox where user_id = :'b' and kind = 'questions_completed'),
          'skipped', 'a type turned off is recorded as skipped, not sent');

-- Quiet hours: silent inside the window, normal outside ----------------------------------------------------------
select tests.authenticate_as(:'b');
select public.set_notification_prefs('{}'::jsonb, :quiet_start_on, :quiet_end_on, null);
select tests.clear_auth();
select private.emit(:'cpl', :'a', 'premium_changed', 'couple', :'cpl', '{"source":"test"}'::jsonb);
select is((select silent from public.notification_outbox where user_id = :'b' and kind = 'premium_changed'), true,
          'inside quiet hours the row is silent (data only, no banner)');
select is((select status from public.notification_outbox where user_id = :'b' and kind = 'premium_changed'), 'pending',
          'and it is still sent');

select tests.authenticate_as(:'b');
select public.set_notification_prefs('{}'::jsonb, :quiet_start_off, :quiet_end_off, null);
select tests.clear_auth();
select private.emit(:'cpl', :'a', 'paired', 'couple', :'cpl', '{}'::jsonb);
select is((select silent from public.notification_outbox where user_id = :'b' and kind = 'paired'), false,
          'outside quiet hours the row is not silent');

-- Quiet hours wrap past midnight (22:00 to 07:00) ----------------------------------------------------------------
update public.notification_prefs set quiet_start = 1320, quiet_end = 420 where user_id = :'b';
select is(private.quiet_now(:'b', '2026-12-17 23:30:00+00'::timestamptz), true, 'quiet at 23:30');
select is(private.quiet_now(:'b', '2026-12-17 03:00:00+00'::timestamptz), true, 'quiet at 03:00');
select is(private.quiet_now(:'b', '2026-12-17 12:00:00+00'::timestamptz), false, 'not quiet at noon');
update public.notification_prefs set quiet_start = null, quiet_end = null where user_id = :'b';
select is(private.quiet_now(:'b', '2026-12-17 23:30:00+00'::timestamptz), false, 'no window, never quiet');

-- Tokens: own rows only, reassigned on sign-in elsewhere -----------------------------------------------------------
select tests.authenticate_as(:'a');
select lives_ok($$select public.register_push_token('token-aaaaaaaaaaaa', 'Pixel')$$, 'a registers a device');
select is((select count(*)::int from public.push_tokens where user_id = :'b'), 0, 'a cannot see b''s tokens');
select throws_ok($$select public.register_push_token('short')$$, 'P0001', 'FLOVE:INVALID:token',
                 'a token that is too short is refused');
select tests.clear_auth();
select is((select count(*)::int from public.push_tokens where user_id = :'a'), 1, 'the device is stored for a');

select tests.authenticate_as(:'b');
select lives_ok($$select public.register_push_token('token-aaaaaaaaaaaa', 'Other')$$,
                'the same token registered by b moves to b');
select is((select count(*)::int from public.push_tokens where user_id = :'b'), 1, 'b now owns it');
select lives_ok($$select public.unregister_push_token('token-aaaaaaaaaaaa')$$, 'b unregisters the device');
select tests.clear_auth();
select is((select count(*)::int from public.push_tokens), 0, 'no device left');

select tests.authenticate_anon();
select throws_ok($$select public.register_push_token('token-anon-1234567')$$, '42501', null,
                 'anon cannot register a token');
select throws_ok($$select count(*) from public.notification_outbox$$, '42501', null,
                 'clients cannot read the outbox at all');
select tests.clear_auth();

-- Preferences RPC validation and reads -----------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.set_notification_prefs('{"streak_milestone": true}'::jsonb, null, null, null)$$,
                 'P0001', 'FLOVE:INVALID:types', 'an unknown type is refused');
select throws_ok($$select public.set_notification_prefs('{"paired": "yes"}'::jsonb, null, null, null)$$,
                 'P0001', 'FLOVE:INVALID:types', 'a value that is not a boolean is refused');
select throws_ok($$select public.set_notification_prefs('{}'::jsonb, 1300, null, null)$$,
                 'P0001', 'FLOVE:INVALID:time', 'quiet hours need both ends');
select is((public.set_notification_prefs('{"new_day": false}'::jsonb, 1320, 420, 1260) -> 'types' ->> 'new_day'),
          'false', 'valid preferences are saved and returned');
select is((public.get_notification_prefs() ->> 'quiet_start')::int, 1320, 'and read back');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.notification_prefs where user_id = :'a'), 0,
          'b cannot read a''s preferences');
select tests.clear_auth();

-- Test push ---------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select lives_ok($$select public.register_push_token('token-aaaaaaaaaaaa', 'Pixel')$$, 'a has a device again');
select is((public.send_test_push() ->> 'devices')::int, 1, 'the test push counts the caller''s devices');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'a' and kind = 'test'
           and status = 'pending' and title_key = 'notif_test_title'), 1, 'and queues one row for them only');

-- Retry, stuck claims and cleanup --------------------------------------------------------------------------------
insert into public.notification_outbox (user_id, kind, title_key, body_key, dedupe_key, status, updated_at)
values (:'a', 'test', 'notif_test_title', 'notif_test_body', 'stuck:' || gen_random_uuid()::text, 'sending',
        now() - interval '10 minutes');
select lives_ok('select private.push_retry()', 'the retry job runs');
select is((select count(*)::int from public.notification_outbox where status = 'sending'
           and updated_at < now() - interval '5 minutes'), 0, 'a claim that stalled is released');
select is((select count(*)::int from public.notification_outbox where dedupe_key like 'stuck:%' and status = 'failed'),
          1, 'and it is marked failed for the next attempt');
select lives_ok('select private.cleanup()', 'the nightly cleanup runs');
select is((select count(*)::int from cron.job where jobname in ('push-retry', 'daily-sets-and-new-day-push', 'cleanup')),
          3, 'the three push jobs are scheduled');

-- New day: the couple's day starts now, in its own time zone ---------------------------------------------------------
select tests.make_couple(:'c', :'d', 'UTC', :now_min) as cpl2 \gset
select private.daily_new_day_tick();
select is((select count(*)::int from public.daily_sets where couple_id = :'cpl2'), 1, 'today''s set is created at the day start');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl2' and type = 'new_day'), 1,
          'one new_day event');
select is((select silent from public.feed_events where couple_id = :'cpl2' and type = 'new_day'), true,
          'new_day is not listed in the feed');
select is((select count(*)::int from public.notification_outbox where user_id = :'c' and kind = 'new_day'), 1,
          'both partners get the push');
select is((select count(*)::int from public.notification_outbox where user_id = :'d' and kind = 'new_day'), 1,
          'for the second partner too');
select private.daily_new_day_tick();
select is((select count(*)::int from public.feed_events where couple_id = :'cpl2' and type = 'new_day'), 1,
          'a second run the same day adds nothing');
select is((select count(*)::int from public.notification_outbox where user_id = :'c' and kind = 'new_day'), 1,
          'and sends nothing twice');

-- The test partner bot: its answer pushes to the caller's device --------------------------------------------------
select tests.create_user('push-tester@example.test', 'Tess') as t \gset
update public.profiles set is_tester = true where id = :'t';
select tests.authenticate_as(:'t');
select public.dev_create_partner();
select public.get_today_set();
select public.dev_partner_act('answer_daily');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'t' and kind = 'question_answered'), 1,
          'the bot answering the day pushes to the caller');
select is((select count(*)::int from public.notification_outbox where user_id = :'t' and kind = 'question_answered'
           and status = 'pending'), 1, 'that push is queued');

select * from finish();
rollback;

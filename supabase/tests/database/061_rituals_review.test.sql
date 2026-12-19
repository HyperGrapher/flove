-- M09 review fixes: couple lock (M1), reminder window (M2), appreciation text in the feed (M4), one push per Tonight
-- save (L1), the bot's Tonight in "do everything" (L7), null inputs (L9). Concurrency itself needs two sessions, which
-- pgTAP does not have: the lock is checked in the function text and the sequential cases are tested.
begin;
select plan(20);

select tests.create_user('rr-g@example.test', 'Gia') as g \gset
select tests.create_user('rr-h@example.test', 'Hal') as h \gset
select tests.make_couple(:'g', :'h') as cpl \gset
select tests.create_user('rr-i@example.test', 'Ivo') as i \gset
select tests.create_user('rr-j@example.test', 'Jan') as j \gset
select tests.make_couple(:'i', :'j') as cpl2 \gset
select tests.create_user('rr-t@example.test', 'Tess') as t \gset
update public.profiles set timezone = 'UTC' where id in (:'g', :'h', :'i', :'j');
update public.couples set timezone = 'UTC', day_start = 0 where id in (:'cpl', :'cpl2');
update public.profiles set is_tester = true where id = :'t';

-- M1: the three writers lock the couple row first.
select matches(pg_get_functiondef('public.rate_day(int,text,text)'::regprocedure), 'from public\.couples where id = v_couple for update',
  'M1: rate_day locks the couple row');
select matches(pg_get_functiondef('public.send_appreciation(text)'::regprocedure), 'from public\.couples where id = v_couple for update',
  'M1: send_appreciation locks the couple row');
select matches(pg_get_functiondef('public.send_nudge()'::regprocedure), 'from public\.couples where id = v_couple for update',
  'M1: send_nudge locks the couple row');

-- M4 and L9: the appreciation text is in the feed payload; a null body is a FLOVE error.
select tests.authenticate_as(:'g');
select lives_ok($$select public.send_appreciation('You made my day')$$, 'Gia sends an appreciation');
select throws_ok($$select public.send_appreciation(null)$$, 'P0001', 'FLOVE:INVALID:body', 'L9: a null body is FLOVE:INVALID:body');
select throws_ok($$select public.send_appreciation('   ')$$, 'P0001', 'FLOVE:INVALID:body', 'a blank body is refused');
select tests.clear_auth();
select is((select payload ->> 'body' from public.feed_events where couple_id = :'cpl' and type = 'appreciation_sent'),
  'You made my day', 'M4: the feed row carries the appreciation text');
select is((select count(*)::int from public.notification_outbox where kind = 'appreciation_sent' and user_id = :'h'), 1,
  'Hal gets the appreciation push');

-- L1: one Tonight save with a mood is one push; a plain mood still pushes.
select tests.authenticate_as(:'g');
select public.rate_day(4, 'ok', 'calm');
select public.set_mood('happy');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where kind = 'day_rated' and user_id = :'h'), 1, 'L1: the rating pushes once');
select is((select count(*)::int from public.notification_outbox where kind = 'mood_set' and user_id = :'h'), 1,
  'L1: only the plain mood pushes, not the mood that came with the rating');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'mood_set'), 1,
  'only the plain mood is in the feed (rate_day ignores its mood)');

-- M2: reminders. Ivo and Jan share a couple (UTC, day starts at midnight).
select tests.authenticate_as(:'i');
select public.set_notification_prefs('{}'::jsonb, null, null, 1430);
select tests.clear_auth();
select tests.authenticate_as(:'j');
select public.set_notification_prefs('{}'::jsonb, null, null, 540);
select tests.clear_auth();
select tests.authenticate_as(:'h');
select public.set_notification_prefs('{}'::jsonb, null, null, 600);
select tests.clear_auth();
select (date_trunc('day', now() at time zone 'UTC') at time zone 'UTC') as d0 \gset

select is(private.send_ritual_reminders(:'d0'::timestamptz + interval '23 hours 59 minutes'), 1,
  'M2: a 23:50 reminder is sent by the run at 23:59');
select is((select count(*)::int from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'i'), 1,
  'M2: Ivo got his 23:50 reminder');
select is(private.send_ritual_reminders(:'d0'::timestamptz + interval '23 hours 59 minutes'), 0, 'M2: a second run sends nothing');
select is(private.send_ritual_reminders(:'d0'::timestamptz + interval '10 hours 1 minute'), 1,
  'M2: a run one minute late still sends the 10:00 reminder (Hal)');
select is((select count(*)::int from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'j'), 0,
  'M2: Jan''s 09:00 reminder is 61 minutes old and is not sent');

-- Already rated: no reminder.
select tests.authenticate_as(:'h');
select public.set_notification_prefs('{}'::jsonb, null, null, 700);
select tests.clear_auth();
select tests.authenticate_as(:'i');
select public.rate_day(3, null, null);
select tests.clear_auth();
select tests.authenticate_as(:'j');
select public.set_notification_prefs('{}'::jsonb, null, null, 800);
select public.rate_day(2, null, null);
select tests.clear_auth();
select is(private.send_ritual_reminders(:'d0'::timestamptz + interval '13 hours 21 minutes'), 0,
  'M2: Jan rated, so no reminder; Hal''s 11:40 reminder is hours old');
select is((select count(*)::int from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'j'), 0, 'M2: nothing for Jan');

-- L7: the bot's Tonight is pending until it rated.
select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select ok((public.dev_partner_status() -> 'pending') ? 'send_feeling', 'L7: the bot has a Tonight to send');
select public.dev_partner_act('send_feeling');
select ok(not ((public.dev_partner_status() -> 'pending') ? 'send_feeling'), 'L7: after the bot rated, send_feeling is not pending');
select tests.clear_auth();

select * from finish();
rollback;

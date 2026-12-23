-- Review M13 (docs/reviews/review-M13-2026-12-22.md) and Burak's decisions of the same day: the next occurrence in the
-- detail (H1), "next together" (H2, L4, M7), all-day reminders (M1), moved events (M3), the job's filters (M7), a
-- changed time zone (M8), birthday names (L5), reminder titles and past offsets (L7), the birthday column (L8), the
-- default reminder of automatic events and "We'll be together" as "both of us".
begin;
select plan(41);

-- M17 (D-254): a new zone counts from the next day; this lets that moment come.
create function tests.next_day_rule(p_couple uuid) returns void language sql security definer as $$
  update public.couples set pending_from = now() where id = p_couple and pending_from is not null;
  select private.settle_day_rules(p_couple);
$$;
grant execute on function tests.next_day_rule(uuid) to authenticated;
select tests.create_user('rev-a@example.test', 'Ada') as a \gset
select tests.create_user('rev-b@example.test', 'Ben') as b \gset
select tests.create_user('rev-c@example.test', 'Cem') as c \gset
select tests.create_user('rev-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset
select tests.make_couple(:'c', :'d', 'UTC') as zoned \gset
select (now() at time zone 'Europe/Berlin')::date as today \gset

-- "We'll be together" means both of us -----------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.create_event('X', null, '2031-01-01 10:00+00', null, false, 'plan', true, 'none', 'me', '{}')$$,
  'P0001', 'FLOVE:INVALID:who', 'together cannot be for me alone');
select throws_ok($$select public.create_event('X', null, '2031-01-01 10:00+00', null, false, 'plan', true, 'none', 'partner', '{}')$$,
  'P0001', 'FLOVE:INVALID:who', 'nor for the partner alone');
select throws_ok($$select public.create_event('X', null, '2031-01-01 10:00+00', null, false, 'plan', false, 'none', 'both', '{}')$$,
  'P0001', 'FLOVE:INVALID:who', 'an event for both is together');
select lives_ok($$select public.create_event('Defaults', null, '2031-01-01 10:00+00', null)$$, 'the defaults are a valid event for both');

-- M1: which reminders an event may have ---------------------------------------------------------------------------------
select throws_ok($$select public.create_event('X', null, '2031-01-01 00:00+01', null, true, 'trip', true, 'none', 'both', '{10}')$$,
  'P0001', 'FLOVE:INVALID:reminders', 'M1: an all-day event takes no "10 minutes before"');
select throws_ok($$select public.create_event('X', null, '2031-01-01 10:00+00', null, false, 'plan', true, 'none', 'both', '{900}')$$,
  'P0001', 'FLOVE:INVALID:reminders', 'M1: a timed event takes no "the day before at 9"');

-- M1: all-day reminders fire at 9:00 local ---------------------------------------------------------------------------------
select public.create_event('Trip', null, '2031-06-10 00:00+02', null, true, 'trip', true, 'none', 'both', '{900,-540}') as trip \gset
select tests.clear_auth();
select private.send_event_reminders('2031-06-09 06:55:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like '%' || :'trip' || '/%'), 0,
  'M1: nothing before 9:00 on the day before');
select private.send_event_reminders('2031-06-09 07:00:00+00');
select private.send_event_reminders('2031-06-09 07:05:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like '%' || :'trip' || '/%'), 2,
  'M1: "the day before" fires once for each at 9:00 local');
select is((select distinct title_key from public.notification_outbox where open_link like '%' || :'trip' || '/%'),
  'notif_event_reminder_tomorrow_title', 'L7: the title says "tomorrow"');
select is((select distinct open_link from public.notification_outbox where open_link like '%' || :'trip' || '/%'),
  'flove://open/event/' || :'trip' || '/2031-06-10', 'H1: the link names the day');
select private.send_event_reminders('2031-06-10 07:00:00+00');
select is((select count(*)::int from public.notification_outbox
           where open_link like '%' || :'trip' || '/%' and title_key = 'notif_event_reminder_today_title'), 2,
  'M1: "on the day" fires at 9:00 local');

-- M3: a moved event --------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.create_event('Supper', null, '2031-07-01 18:00+00', null, false, 'date', true, 'none', 'both', '{60}') as supper \gset
select tests.authenticate_as(:'b');
select public.respond_event(:'supper', 'yes');
select tests.authenticate_as(:'a');
select public.update_event(:'supper', 'Supper out', null, '2031-07-01 18:00+00', null, false, 'date', true, 'none', 'both', '{60}');
select is((select partner_response from public.get_event(:'supper')), 'yes', 'M3: a new title keeps the partner''s answer');
select tests.clear_auth();
select is((select body_key from public.notification_outbox where user_id = :'b' and kind = 'event_updated'
           order by created_at desc limit 1), 'notif_event_updated_body', 'M3: and the usual push');
select private.send_event_reminders('2031-07-01 17:00:00+00');
select is((select count(*)::int from public.event_reminders_sent where event_id = :'supper'), 1, 'M3: the 1-hour reminder was sent');
delete from public.notification_outbox where kind = 'event_updated';
select tests.authenticate_as(:'a');
select public.update_event(:'supper', 'Supper out', null, '2031-07-01 19:00+00', null, false, 'date', true, 'none', 'both', '{60}');
select is((select partner_response from public.get_event(:'supper')), null, 'M3: a new time takes the answer back');
select tests.clear_auth();
select is((select body_key from public.notification_outbox where user_id = :'b' and kind = 'event_updated'),
  'notif_event_updated_reanswer_body', 'M3: and the push asks for a new one');
select private.send_event_reminders('2031-07-01 18:00:00+00');
select is((select count(*)::int from public.notification_outbox
           where user_id = :'a' and kind = 'event_reminder' and open_link like '%' || :'supper' || '/%'), 2,
  'M3: the reminder fires again for the new time');

-- L7: offsets that had passed when the event was saved ------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.create_event('Soon', null, now() + interval '5 minutes', null, false, 'plan', true, 'none', 'both', '{0,30,60}') as soon \gset
select tests.clear_auth();
select private.send_event_reminders(now());
select is((select count(*)::int from public.notification_outbox where open_link like '%' || :'soon' || '/%'), 0,
  'L7: the 30 and 60 minute reminders of an event 5 minutes ahead are not sent');
select private.send_event_reminders(now() + interval '5 minutes');
select is((select distinct title_key from public.notification_outbox where open_link like '%' || :'soon' || '/%'),
  'notif_event_reminder_now_title', 'L7: the one at the start is, titled "now"');

-- M7: the job's filters --------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.create_event('Long ago', null, '2020-01-01 10:00+00', null, false, 'plan', true, 'none', 'both', '{0}') as old \gset
select tests.clear_auth();
select lives_ok($$select private.send_event_reminders('2031-08-01 10:00+00')$$, 'M7: the job runs');
select is((select count(*)::int from public.event_reminders_sent where event_id = :'old'), 0, 'M7: an old one-off event is skipped');

-- Birthdays: the default reminder, the current name, hidden ------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.set_birthday('1994-03-14');
select is((select reminders from public.events where auto_key = 'birthday:' || :'a'), '{900}'::int[],
  'a birthday reminds the day before at 9 by default');
select is((select reminders from public.events where couple_id = :'cpl' and auto_key = 'anniversary'), null,
  'there is no anniversary without a start date');
select public.set_together_since('2025-05-05');
select is((select reminders from public.events where couple_id = :'cpl' and auto_key = 'anniversary'), '{900}'::int[],
  'and so does the anniversary');
select is((select next_occurrence from public.get_event((select id from public.events where auto_key = 'birthday:' || :'a'))),
  (select min(make_date(y, 3, 14)) from generate_series(extract(year from :'today'::date)::int, extract(year from :'today'::date)::int + 1) y
   where make_date(y, 3, 14) >= :'today'::date),
  'H1: a birthday''s next occurrence is this year''s or next year''s, not 1994');
select tests.clear_auth();
update public.profiles set display_name = 'Ada Nova' where id = :'a';
select private.send_event_reminders('2031-03-13 08:00:00+00');
select is((select count(*)::int from public.notification_outbox where body_args ->> 'kind' = 'birthday'), 2,
  'the birthday reminds both once, the day before at 9:00 local');
select is((select body_args ->> 'title' from public.notification_outbox where user_id = :'b' and body_args ->> 'kind' = 'birthday'),
  'Ada Nova', 'L5: with the name as it is now');
select is((select body_args ->> 'own' from public.notification_outbox where user_id = :'a' and body_args ->> 'kind' = 'birthday'),
  'true', 'and the person knows it is their own');
select tests.authenticate_as(:'a');
select public.set_event_hidden((select id from public.events where auto_key = 'birthday:' || :'a'), true);
select tests.clear_auth();
select private.send_event_reminders('2032-03-13 08:00:00+00');
select is((select count(*)::int from public.notification_outbox where body_args ->> 'kind' = 'birthday'), 2,
  'a hidden birthday does not remind');

-- L8 -----------------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$update public.profiles set birthday = '1800-01-01' where id = auth.uid()$$, '42501', null,
  'L8: the birthday is only set through set_birthday');

-- H1: next occurrence of a repeating and of a past event ----------------------------------------------------------------
select public.create_event('Old weekly', null, now() - interval '30 days', null, false, 'plan', true, 'weekly', 'both', '{}') as wk \gset
select ok((select next_occurrence >= :'today'::date and next_occurrence < :'today'::date + 7
             and (next_occurrence - (starts_at at time zone 'Europe/Berlin')::date) % 7 = 0
           from public.get_event(:'wk')), 'H1: a weekly event''s next occurrence is within a week');
select is((select next_occurrence from public.get_event(:'old')), null, 'H1: a past one-off event has none left');
select is((select next_starts_at from public.get_event(:'trip')), '2031-06-09 22:00+00'::timestamptz,
  'H1: with its start');

-- H2, L4: next together --------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'c');
select public.create_event('Ended', null, now() - interval '3 hours', null, false, 'plan', true, 'none', 'both', '{}') as ended \gset
select public.create_event('Running', null, now() - interval '1 hour', now() + interval '1 hour', false, 'plan', true, 'none', 'both', '{}') as running \gset
select public.create_event('Next', null, now() + interval '2 days', null, false, 'plan', true, 'none', 'both', '{}') as nxt \gset
select public.create_event('Later', null, now() + interval '900 days', null, false, 'plan', true, 'none', 'both', '{}') as later \gset
select is((select event_id from public.next_together()), :'running',
  'H2: a running event is still next; one that started without an end is not (D-209)');
select public.update_event(:'running', 'Running', null, now() - interval '1 hour', now() - interval '1 minute', false, 'plan', true, 'none', 'both', '{}');
select is((select event_id from public.next_together()), :'nxt', 'H2: an event past its end is not');
select tests.authenticate_as(:'d');
select public.respond_event(:'nxt', 'no');
select is((select event_id from public.next_together()), :'later',
  'L4: an event with a No is skipped, and a one-off far ahead still counts');
select tests.authenticate_as(:'c');
select public.delete_event(:'later');
select public.create_event('Weekly from 2029', null, now() + interval '800 days', null, false, 'plan', true, 'weekly', 'both', '{}') as future \gset
select is((select event_id from public.next_together()), :'future', 'M7: a repeating event that starts far ahead counts');

-- M8: a changed time zone ----------------------------------------------------------------------------------------------
select public.create_event('Day off', null, '2031-09-10 00:00+00', null, true, 'plan', true, 'none', 'both', '{}') as dayoff \gset
select public.set_birthday('1990-04-02');
select public.set_couple_timezone('America/New_York');
select tests.next_day_rule(private.my_couple_id());
select is((select (starts_at at time zone 'America/New_York') from public.events where id = :'dayoff'), '2031-09-10 00:00'::timestamp,
  'M8: an all-day event stays on its day going west');
select is((select (starts_at at time zone 'America/New_York') from public.events where auto_key = 'birthday:' || :'c'),
  '1990-04-02 00:00'::timestamp, 'M8: and so does a birthday');
select public.set_couple_timezone('Europe/Istanbul');
select tests.next_day_rule(private.my_couple_id());
select is((select (starts_at at time zone 'Europe/Istanbul') from public.events where id = :'dayoff'), '2031-09-10 00:00'::timestamp,
  'M8: going east too');
select is((select (starts_at at time zone 'Europe/Istanbul') from public.events where auto_key = 'birthday:' || :'c'),
  '1990-04-02 00:00'::timestamp, 'M8: birthday');

select tests.clear_auth();
select * from finish();
rollback;

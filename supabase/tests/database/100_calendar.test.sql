-- M13: the shared calendar (docs/plan/M13-calendar.md, docs/design/02-backend.md 4.9). Covers: recurrence in the couple's
-- time zone (weekly, month ends, 29 February, the daylight saving week in Berlin and no change in Istanbul), creating,
-- editing and deleting with the validation messages, who may do what, the answers, the automatic birthdays and the
-- anniversary (created once, updated in place, hidden stays hidden, cleared with the birthday), next_together, the
-- reminder job (once per reminder, attendees only, the reminder switch), the feed rows and pushes (attendees only),
-- RLS across couples, and the Test partner's calendar actions.
begin;
select plan(86);

select tests.create_user('cal-a@example.test', 'Ada') as a \gset
select tests.create_user('cal-b@example.test', 'Ben') as b \gset
select tests.create_user('cal-c@example.test', 'Cem') as c \gset
select tests.create_user('cal-d@example.test', 'Dora') as d \gset
select tests.create_user('cal-x@example.test', 'Xena') as x \gset
select tests.create_user('cal-e@example.test', 'Eve') as e \gset
select tests.make_couple(:'a', :'b', 'Europe/Berlin') as cpl \gset
select tests.make_couple(:'c', :'d', 'Europe/Istanbul') as other \gset
update public.profiles set is_tester = true where id = :'e';

-- Recurrence ----------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select public.create_event('Weekly walk', null, '2027-01-04 18:00:00+01', null, false, 'plan', false, 'weekly', 'me', '{}') as weekly \gset
select public.create_event('Rent', null, '2027-01-31 09:00:00+01', null, false, 'other', false, 'monthly', 'me', '{}') as rent \gset
select public.create_event('Leap day', null, '2028-02-29 10:00:00+01', null, false, 'other', false, 'yearly', 'me', '{}') as leap \gset
select public.create_event('Standing dinner', null, '2027-03-21 20:00:00+01', null, false, 'plan', false, 'weekly', 'me', '{}') as dst \gset

select is((select array_agg(occurrence order by occurrence) from public.events_between('2027-01-01', '2027-01-31') where event_id = :'weekly'),
  array['2027-01-04', '2027-01-11', '2027-01-18', '2027-01-25']::date[], 'a weekly event falls on its weekday in every week');
select is((select array_agg(occurrence order by occurrence) from public.events_between('2027-01-01', '2027-03-31') where event_id = :'rent'),
  array['2027-01-31', '2027-02-28', '2027-03-31']::date[], 'monthly on the 31st falls on the last day of a shorter month');
select is((select array_agg(occurrence order by occurrence) from public.events_between('2028-01-01', '2029-03-01') where event_id = :'leap'),
  array['2028-02-29', '2029-02-28']::date[], 'a 29 February yearly event falls on 28 February in the years without one');
select is((select array_agg(to_char(starts_at at time zone 'Europe/Berlin', 'HH24:MI') order by occurrence)
           from public.events_between('2027-03-20', '2027-04-04') where event_id = :'dst'),
  array['20:00', '20:00', '20:00']::text[], 'the local time stays 20:00 across the daylight saving change in Berlin');
select is((select to_char(starts_at at time zone 'UTC', 'HH24:MI') from public.events_between('2027-03-20', '2027-04-04')
           where event_id = :'dst' and occurrence = '2027-03-28'), '18:00', 'the UTC time moves with the change (summer time, 18:00 UTC)');
select is((select to_char(starts_at at time zone 'UTC', 'HH24:MI') from public.events_between('2027-03-20', '2027-04-04')
           where event_id = :'dst' and occurrence = '2027-03-21'), '19:00', 'before the change it is 19:00 UTC');
select is((select count(*)::int from public.events_between('2027-01-01', '2027-01-31') where event_id = :'weekly' and occurrence = '2027-02-01'),
  0, 'an occurrence only appears on its own day');

select tests.authenticate_as(:'c');
select public.create_event('Istanbul walk', null, '2027-03-21 20:00:00+03', null, false, 'plan', false, 'weekly', 'me', '{}') as ist \gset
select is((select to_char(starts_at at time zone 'UTC', 'HH24:MI') from public.events_between('2027-03-20', '2027-04-04')
           where event_id = :'ist' and occurrence = '2027-03-28'), '17:00', 'Istanbul has no daylight saving change: 20:00 local is 17:00 UTC all spring');
select is((select count(*)::int from public.events_between('2027-03-01', '2027-03-31')), 2, 'the other couple''s weekly event has two days in March');

-- Who may see and change what -------------------------------------------------------------------------------------------
select tests.authenticate_as(:'x');
select throws_ok($$select * from public.events_between('2027-01-01', '2027-01-31')$$, 'P0001', 'FLOVE:NOT_PAIRED', 'a user without a couple cannot read the calendar');
select is((select count(*)::int from public.events), 0, 'a stranger sees no events');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.events where couple_id = :'cpl'), 0, 'the other couple cannot see this couple''s events');

-- Validation ------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.create_event('   ', null, '2030-01-01 10:00+00', null)$$, 'P0001', 'FLOVE:INVALID:title', 'a blank title is refused');
select throws_ok($$select public.create_event(repeat('t', 81), null, '2030-01-01 10:00+00', null)$$, 'P0001', 'FLOVE:INVALID:title', 'a title over 80 characters is refused');
select throws_ok($$select public.create_event('Dinner', repeat('n', 1001), '2030-01-01 10:00+00', null)$$, 'P0001', 'FLOVE:INVALID:notes', 'notes over 1000 characters are refused');
select throws_ok($$select public.create_event('Dinner', null, '2030-01-01 10:00+00', '2030-01-01 09:00+00')$$, 'P0001', 'FLOVE:INVALID:ends_at', 'an event cannot end before it starts');
select throws_ok($$select public.create_event('Dinner', null, '2030-01-01 10:00+00', null, false, 'party')$$, 'P0001', 'FLOVE:INVALID:kind', 'an unknown kind is refused');
select throws_ok($$select public.create_event('Dinner', null, '2030-01-01 10:00+00', null, false, 'date', true, 'daily')$$, 'P0001', 'FLOVE:INVALID:recurrence', 'daily recurrence is not offered');
select throws_ok($$select public.create_event('Dinner', null, '2030-01-01 10:00+00', null, false, 'date', false, 'none', 'nobody')$$, 'P0001', 'FLOVE:INVALID:who', 'an unknown attendee is refused');
select throws_ok($$select public.create_event('Dinner', null, '2030-01-01 10:00+00', null, false, 'date', true, 'none', 'both', '{5}')$$, 'P0001', 'FLOVE:INVALID:reminders', 'a reminder that is not offered is refused');
select throws_ok($$select public.create_event('Dinner', null, null, null)$$, 'P0001', 'FLOVE:INVALID:starts_at', 'an event needs a start');

-- Creating, editing and deleting ----------------------------------------------------------------------------------------
select public.create_event('Dinner', 'Karaköy, the new place', '2030-05-10 19:00:00+02', null, false, 'date', true, 'none', 'both', '{10}') as dinner \gset
select public.create_event('Ada alone', null, '2030-05-11 10:00:00+02', null, false, 'plan', false, 'none', 'me', '{}') as alone \gset
select public.create_event('Not together', null, '2030-05-09 19:00:00+02', null, false, 'plan', false, 'none', 'partner', '{}') as plain \gset

select is((select title from public.events where id = :'dinner'), 'Dinner', 'the creator saves the event');
select is((select count(*)::int from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), 1, 'the event is in the calendar on its day');
select public.update_event(:'dinner', 'Dinner out', 'Karaköy', '2030-05-10 20:00:00+02', null, false, 'date', true, 'none', 'both', '{10,60}');
select is((select starts_at from public.events where id = :'dinner'), '2030-05-10 18:00:00+00'::timestamptz, 'an update changes the start');
select tests.authenticate_as(:'b');
select throws_ok(format($$select public.update_event(%L, 'Hack', null, '2030-05-10 20:00:00+02', null)$$, :'dinner'), 'P0001', 'FLOVE:FORBIDDEN', 'a partner cannot edit the other''s event');

select throws_ok(format($$select public.delete_event(%L)$$, :'dinner'), 'P0001', 'FLOVE:FORBIDDEN', 'Ben cannot delete Ada''s event');
select throws_ok(format($$select public.respond_event(%L, 'yes')$$, :'alone'), 'P0001', 'FLOVE:FORBIDDEN', 'Ben is not asked to attend a "me" event');
select throws_ok($$select public.respond_event((select id from public.events where title = 'Dinner out'), 'later')$$, 'P0001', 'FLOVE:INVALID:status', 'an answer must be yes, maybe or no');
select public.respond_event(:'dinner', 'yes');
select is((select my_response from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), 'yes', 'Ben sees his own answer');
select is((select partner_response from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), null, 'and no partner answer yet for Ben''s view of Ada''s side');

select tests.authenticate_as(:'a');
select is((select partner_response from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), 'yes', 'Ada sees Ben''s answer');
select is((select my_response from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), null, 'Ada has not answered her own event');
select public.respond_event(:'dinner', 'maybe');
select is((select my_response from public.events_between('2030-05-10', '2030-05-10') where event_id = :'dinner'), 'maybe', 'an answer can change until the end');
select public.respond_event(:'dinner', 'yes');

-- Next together ----------------------------------------------------------------------------------------------------
select is((select event_id from public.next_together()), :'dinner', 'the next together is the next event flagged "together", not the plan the day before');
select is((select count(*)::int from public.events_between('2030-05-09', '2030-05-09') where event_id = :'plain'), 1, 'a plan that is not "together" is still in the calendar');

-- Automatic events -------------------------------------------------------------------------------------------------------
select public.set_birthday('1992-02-29');
select is((select count(*)::int from public.events_between('2027-02-27', '2027-03-01') where auto and kind = 'birthday' and person_id = :'a'),
  1, 'a 29 February birthday shows on 28 February in 2027');
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto_key = 'birthday:' || :'a'), 1, 'the birthday is one event for Ada');
select public.set_together_since('2025-03-03');
select is((select occurrence from public.events_between('2027-03-01', '2027-03-05') where kind = 'anniversary'), '2027-03-03'::date,
  'the anniversary is yearly from the start date');
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto_key = 'anniversary'), 1, 'the anniversary is created once');
select throws_ok(format($$select public.respond_event(%L, 'yes')$$, (select id from public.events where kind = 'anniversary')), 'P0001', 'FLOVE:INVALID:event', 'an automatic event takes no answers');
select public.set_birthday('1992-06-10');
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto_key = 'birthday:' || :'a'), 1, 'a new birthday updates the event, it does not add one');
select is((select count(*)::int from public.events_between('2027-06-09', '2027-06-11') where person_id = :'a' and occurrence = '2027-06-10'), 1, 'and it moves to the new day');
select public.set_birthday('1992-06-10');
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto_key = 'birthday:' || :'a'), 1, 'the same birthday again changes nothing');
select public.set_event_hidden((select id from public.events where auto_key = 'birthday:' || :'a'), true);
select public.set_birthday('1992-07-01');
select is((select hidden from public.events where couple_id = :'cpl' and auto_key = 'birthday:' || :'a'), true, 'a re-sync keeps a hidden birthday hidden');
select is((select count(*)::int from public.events_between('2027-06-01', '2027-08-01') where person_id = :'a'), 0, 'a hidden birthday is not in the calendar');
select throws_ok($$select public.update_event((select id from public.events where kind = 'anniversary'), 'Hack', null, now(), null)$$,
  'P0001', 'FLOVE:FORBIDDEN', 'an automatic event cannot be edited');
select throws_ok($$select public.delete_event((select id from public.events where kind = 'anniversary'))$$, 'P0001', 'FLOVE:FORBIDDEN', 'an automatic event cannot be deleted');
select throws_ok(format($$select public.set_event_hidden(%L, true)$$, :'dinner'), 'P0001', 'FLOVE:FORBIDDEN', 'only an automatic event can be hidden');
select public.set_birthday(null);
select is((select count(*)::int from public.events where couple_id = :'cpl' and auto_key = 'birthday:' || :'a'), 0, 'clearing the birthday removes its event');

-- Feed rows and pushes ---------------------------------------------------------------------------------------------------
select tests.clear_auth();
select is((select payload from public.feed_events where type = 'event_created' and subject_id = :'dinner'), '{"title": "Dinner"}'::jsonb,
  'the feed row of a new event carries its title and nothing else');
select is((select count(*)::int from public.feed_events where type = 'event_created' and subject_id = :'alone'), 1, 'a "me" event is still in the feed for its creator');
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and open_link = 'flove://open/event/' || :'alone'
           and title_key = 'notif_event_added_title'), 1,
  'a "me" event tells the partner it was added (D-206)');
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'event_created' and open_link = 'flove://open/event/' || :'dinner'),
  1, 'a shared event is pushed to the partner once');
select is((select count(*)::int from public.feed_events where type = 'event_response' and subject_id = :'dinner' and silent = false), 3,
  'each answer is a feed row (Ben yes, Ada maybe, Ada yes)');
select is((select payload from public.feed_events where type = 'event_response' and subject_id = :'dinner' order by created_at desc limit 1),
  '{"title": "Dinner out", "status": "yes"}'::jsonb, 'an answer row carries the title as it is now and the answer');
select is((select count(*)::int from public.notification_outbox where kind = 'event_response'), 0, 'an answer is not pushed');
select is((select silent from public.feed_events where type = 'event_changed' order by created_at desc limit 1), true,
  'a change to the calendar that is not a feed row is silent');

-- Deleting is the creator's, and the partner's phone refetches silently
select tests.authenticate_as(:'a');
select public.delete_event(:'alone');
select is((select count(*)::int from public.events where id = :'alone'), 0, 'the creator deletes an event');

-- Reminders -------------------------------------------------------------------------------------------------------------
select public.create_event('Reminder test', null, '2031-06-01 18:00:00+00', null, false, 'date', true, 'none', 'both', '{10}') as rem \gset
select public.create_event('Me reminder', null, '2031-06-02 18:00:00+00', null, false, 'plan', false, 'none', 'me', '{0}') as memrem \gset
select public.create_event('Pref test', null, '2031-06-03 18:00:00+00', null, false, 'plan', true, 'none', 'both', '{0}') as prefrem \gset
select tests.clear_auth();

select private.send_event_reminders('2031-06-01 17:40:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like 'flove://open/event/' || :'rem' || '/%' and kind = 'event_reminder'), 0,
  'a reminder is not due twenty minutes ahead');
select private.send_event_reminders('2031-06-01 17:52:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like 'flove://open/event/' || :'rem' || '/%' and kind = 'event_reminder'), 2,
  'a reminder ten minutes ahead reaches both attendees');
select private.send_event_reminders('2031-06-01 17:58:00+00');
select private.send_event_reminders('2031-06-01 18:03:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like 'flove://open/event/' || :'rem' || '/%' and kind = 'event_reminder'), 2,
  'and each reminder is sent once, however often the job runs');
select is((select count(*)::int from public.event_reminders_sent where event_id = :'rem'), 1, 'the sent reminder is recorded once');
select private.send_event_reminders('2031-06-01 18:20:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like 'flove://open/event/' || :'rem' || '/%' and kind = 'event_reminder'), 2,
  'a reminder is not sent after the event has started');

select private.send_event_reminders('2031-06-02 18:01:00+00');
select is((select count(*)::int from public.notification_outbox where open_link like 'flove://open/event/' || :'memrem' || '/%' and kind = 'event_reminder'), 1,
  'a "me" reminder reaches its creator only');
select is((select user_id from public.notification_outbox where open_link like 'flove://open/event/' || :'memrem' || '/%' and kind = 'event_reminder'), :'a'::uuid,
  'and the creator is Ada');

insert into public.notification_prefs (user_id, types) values (:'b', '{"event_reminder": false}')
  on conflict (user_id) do update set types = excluded.types;

select private.send_event_reminders('2031-06-03 18:00:00+00');
select is((select status from public.notification_outbox where user_id = :'b' and open_link like 'flove://open/event/' || :'prefrem' || '/%' and kind = 'event_reminder'), 'skipped',
  'a reminder switched off for the partner is skipped');
select is((select status from public.notification_outbox where user_id = :'a' and open_link like 'flove://open/event/' || :'prefrem' || '/%' and kind = 'event_reminder'), 'pending',
  'and still sent to the other attendee');
select is((select count(*)::int from cron.job where jobname = 'event-reminders'), 1, 'the reminder job is scheduled every five minutes');

-- Validation of the range and RLS of the reminder record ----------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select * from public.events_between('2027-03-02', '2027-03-01')$$, 'P0001', 'FLOVE:INVALID:range', 'a range that ends before it starts is refused');
select throws_ok($$select * from public.events_between('2020-01-01', '2030-01-01')$$, 'P0001', 'FLOVE:INVALID:range', 'a range over 800 days is refused');
select throws_ok($$select count(*) from public.event_reminders_sent$$, '42501', null, 'the reminder record is not readable through the API');

-- The Test partner: a bot plans an event and a birthday, and answers the events of mine -----------------------------------
select tests.authenticate_as(:'e');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select is(public.dev_partner_act('plan_event', '{"minutes": 60, "title": "Bot dinner"}') ->> 'result', 'ok', 'the bot plans an event');
select is((select count(*)::int from public.events where title = 'Bot dinner' and together), 1, 'with "We''ll be together" on');
select is(public.dev_partner_act('set_birthday', '{"day": "1994-03-14"}') ->> 'result', 'ok', 'the bot sets its birthday');
select is((select count(*)::int from public.events where auto_key = 'birthday:' || :'bot'), 1, 'and the birthday event appears for the couple');

select public.create_event('Eve plan', null, '2032-01-10 19:00:00+01', null, false, 'date', true, 'none', 'both', '{}') as evplan \gset
select ok((public.dev_partner_status() -> 'pending') ? 'respond_events', 'an event the bot is asked to attend is pending');
select is(public.dev_partner_act('respond_events') ->> 'count', '1', 'the bot answers yes to it');
select is((select partner_response from public.event_list() where event_id = :'evplan'), 'yes', 'and Eve sees the answer');
select is(public.dev_partner_act('respond_events') ->> 'result', 'nothing_pending', 'the second run answers nothing');
select ok(not ((public.dev_partner_status() -> 'pending') ? 'respond_events'), 'nothing is pending afterwards');
select tests.clear_auth();
select is((select count(*)::int from cron.job where jobname = 'event-reminders' and active), 1, 'the job is active');

-- One event in full (the editor and the detail screen) -------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is((select starts_at from public.get_event(:'weekly')), '2027-01-04 17:00:00+00'::timestamptz,
  'the detail shows the first occurrence, not the day it is shown on');
select is((select partner_response from public.get_event(:'dinner')), 'yes', 'the detail has the partner''s answer');
select is((select my_response from public.get_event(:'dinner')), 'yes', 'and my own');
select tests.authenticate_as(:'c');
select throws_ok(format($$select * from public.get_event(%L)$$, :'weekly'), 'P0001', 'FLOVE:NOT_FOUND', 'another couple''s event is not found');
select tests.authenticate_as(:'x');
select throws_ok($$select * from public.get_event(gen_random_uuid())$$, 'P0001', 'FLOVE:NOT_PAIRED', 'a user without a couple cannot read an event');
select tests.clear_auth();

select * from finish();
rollback;

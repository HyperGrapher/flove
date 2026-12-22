-- M13 follow-up of 2026-12-22: two reminders of one event each fire once, quiet hours make a reminder quiet (not
-- silent), and a "Just me" event reaches the partner.
begin;
select plan(22);

select tests.create_user('fu-a@example.test', 'Ada') as a \gset
select tests.create_user('fu-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b', 'Europe/Istanbul') as cpl \gset
update public.profiles set timezone = 'Europe/Istanbul' where id in (:'a', :'b');
-- Ada has no quiet hours yet; Ben's are 23:00 to 08:00.
insert into public.notification_prefs (user_id, quiet_start, quiet_end) values (:'b', 1380, 480)
  on conflict (user_id) do update set quiet_start = 1380, quiet_end = 480;

-- Two reminders of one event -------------------------------------------------------------------------------------------
-- 12:02 to 13:02 in Istanbul (09:02 UTC): the 2-hour reminder is due 07:02 UTC, the 1-hour one 08:02 UTC.
select tests.authenticate_as(:'a');
select public.create_event('Lunch', null, '2031-03-10 09:02+00', '2031-03-10 10:02+00', false, 'date', true, 'none',
  'both', '{120,60}') as lunch \gset
select tests.clear_auth();

create temp view lunch_pushes as
  select user_id, title_key, quiet, silent from public.notification_outbox
  where kind = 'event_reminder' and open_link like '%/' || (select id::text from public.events where title = 'Lunch') || '/%';

select private.send_event_reminders('2031-03-10 07:01:00+00');
select is((select count(*)::int from lunch_pushes), 0, 'nothing before the 2-hour reminder is due');
select private.send_event_reminders('2031-03-10 07:02:00+00');
select private.send_event_reminders('2031-03-10 07:05:00+00');
select private.send_event_reminders('2031-03-10 07:07:00+00');
select is((select count(*)::int from lunch_pushes where title_key = 'notif_event_reminder_2h_title'), 2,
  'the 2-hour reminder: one row per attendee');
select is((select count(*)::int from lunch_pushes), 2, 'and nothing else yet');
select private.send_event_reminders('2031-03-10 08:02:00+00');
select private.send_event_reminders('2031-03-10 08:05:00+00');
select private.send_event_reminders('2031-03-10 08:07:00+00');
select is((select count(*)::int from lunch_pushes where title_key = 'notif_event_reminder_1h_title'), 2,
  'the 1-hour reminder: one row per attendee');
select is((select count(*)::int from lunch_pushes), 4, 'two reminders, two people');
select is((select count(*)::int from lunch_pushes where quiet or silent), 0,
  '10:02 in Istanbul is outside 23:00 to 08:00');

-- Quiet hours over the first reminder ----------------------------------------------------------------------------------
update public.notification_prefs set quiet_start = 1380, quiet_end = 660 where user_id = :'b';  -- until 11:00
select tests.authenticate_as(:'a');
select public.create_event('Brunch', null, '2031-03-11 09:02+00', null, false, 'date', true, 'none', 'both',
  '{120,60}') as brunch \gset
select tests.clear_auth();
select private.send_event_reminders('2031-03-11 07:05:00+00');
select is((select quiet from public.notification_outbox where user_id = :'b' and open_link like '%' || :'brunch' || '/%'),
  true, 'a reminder in quiet hours is quiet');
select is((select silent from public.notification_outbox where user_id = :'b' and open_link like '%' || :'brunch' || '/%'),
  false, 'and not silent, so it is shown');
select is((select quiet from public.notification_outbox where user_id = :'a' and open_link like '%' || :'brunch' || '/%'),
  false, 'quiet hours are each person''s own');
update public.notification_prefs set quiet_start = null, quiet_end = null where user_id = :'b';

-- A "Just me" event ----------------------------------------------------------------------------------------------------
delete from public.notification_outbox;
select tests.authenticate_as(:'a');
select public.create_event('Dentist', null, '2031-04-01 09:00+00', null, false, 'plan', false, 'none', 'me',
  '{60}') as dentist \gset
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'event_created'), 1,
  'the partner is pushed once');
select is((select title_key from public.notification_outbox where user_id = :'b' and kind = 'event_created'),
  'notif_event_added_title', 'with its own text');
select is((select body_args ->> 'title' from public.notification_outbox where user_id = :'b'), 'Dentist',
  'which names the event');
select is((select open_link from public.notification_outbox where user_id = :'b'),
  'flove://open/event/' || :'dentist', 'and opens it');
select is((select count(*)::int from public.notification_outbox where user_id = :'a'), 0, 'the creator is not pushed');
select is((select payload ->> 'just_me' from public.feed_events where subject_id = :'dentist'::uuid and type = 'event_created'),
  'true', 'the feed row says it is just theirs');

delete from public.notification_outbox;
select tests.authenticate_as(:'a');
select public.update_event(:'dentist', 'Dentist', 'Bring the card', '2031-04-01 09:00+00', null, false, 'plan', false,
  'none', 'me', '{60}');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox), 0, 'a change to it pushes nobody');
select is((select count(*)::int from public.feed_events where subject_id = :'dentist'::uuid and type = 'event_updated'
           and payload ->> 'just_me' = 'true'), 1, 'but is a feed row');
select private.send_event_reminders('2031-04-01 08:00:00+00');
select is((select count(*)::int from public.notification_outbox where user_id = :'b'), 0,
  'the partner gets no reminder for it');
select is((select count(*)::int from public.notification_outbox where user_id = :'a' and kind = 'event_reminder'), 1,
  'the creator does');

-- "Just <partner>" is unchanged ----------------------------------------------------------------------------------------
delete from public.notification_outbox;
select tests.authenticate_as(:'a');
select public.create_event('Your checkup', null, '2031-05-01 09:00+00', null, false, 'plan', false, 'none', 'partner',
  '{60}') as checkup \gset
select tests.clear_auth();
select is((select title_key from public.notification_outbox where user_id = :'b'), 'notif_event_created_title',
  '"planned"');
select is((select payload ->> 'just_me' from public.feed_events where subject_id = :'checkup'::uuid), null,
  'not marked');
select private.send_event_reminders('2031-05-01 08:00:00+00');
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'event_reminder'), 1,
  'and the partner is reminded');

select * from finish();
rollback;

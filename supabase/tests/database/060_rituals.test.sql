-- M09: tonight's ritual, moods, appreciations, nudges and the ritual reminder (docs/plan/M09-tonight-and-rituals.md).
begin;
select plan(43);

select tests.create_user('ritual-a@example.test', 'Ada') as a \gset
select tests.create_user('ritual-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.create_user('ritual-c@example.test', 'Cem') as c \gset
select tests.create_user('ritual-d@example.test', 'Dora') as d \gset
select tests.make_couple(:'c', :'d') as cpl2 \gset
select tests.create_user('ritual-e@example.test', 'Eve') as e \gset
select tests.create_user('ritual-f@example.test', 'Finn') as f \gset
select tests.make_couple(:'e', :'f') as cpl3 \gset
select tests.create_user('ritual-x@example.test', 'Xena') as x \gset

update public.profiles set timezone = 'UTC' where id in (:'a', :'b', :'e', :'f');

-- Ada rates her day first (with a mood and one line).
select tests.authenticate_as(:'a');
select is((public.rate_day(4, 'Long day, good walk', 'tired') -> 'my_rating' ->> 'rating'), '4', 'Ada rates her day');
select is((public.tonight_state() -> 'my_rating' ->> 'line'), 'Long day, good walk', 'Ada sees her own line');
select is((public.tonight_state() ->> 'partner_rated')::boolean, false, 'the partner has not rated yet');
select is((select count(*)::int from public.day_ratings where user_id = :'b'), 0, 'Ada cannot read Ben''s rating yet');
select is((select count(*)::int from public.moods where user_id = :'a'), 0, 'rating the day stores no mood (feelings are separate)');
select tests.clear_auth();

-- Ben sees that Ada rated, but not her rating.
select tests.authenticate_as(:'b');
select is((public.tonight_state() ->> 'partner_rated')::boolean, true, 'Ben sees that Ada rated');
select is((public.tonight_state() ->> 'partner_rating'), null, 'Ben does not see her rating before he rates (reveal rule)');
select is((select count(*)::int from public.day_ratings where user_id = :'a'), 0, 'Ben cannot read Ada''s row before he rates');
select is((select count(*)::int from public.moods where user_id = :'a'), 0, 'Ben sees no mood from Ada''s rating');
select is((public.rate_day(2, 'Tired too', null) -> 'partner_rating' ->> 'rating'), '4', 'Ben rates and now sees Ada''s rating');
select is((select count(*)::int from public.day_ratings where user_id = :'a'), 1, 'after rating Ben can read Ada''s row');
select throws_ok($$select public.rate_day(5, null, null)$$, 'P0001', 'FLOVE:CONFLICT', 'Ben cannot change his rating after Ada has rated');
select tests.clear_auth();

-- Ada's rating is locked once Ben has rated.
select tests.authenticate_as(:'a');
select throws_ok($$select public.rate_day(1, null, null)$$, 'P0001', 'FLOVE:CONFLICT', 'Ada''s rating is locked after Ben rated');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'ritual_completed'), 1,
  'both rated: one ritual_completed event');
select tests.clear_auth();

-- Before the partner rated, a rating can change.
select tests.authenticate_as(:'c');
select is((public.rate_day(2, null, null) -> 'my_rating' ->> 'rating'), '2', 'Cem rates 2');
select is((public.rate_day(5, 'Changed my mind', null) -> 'my_rating' ->> 'rating'), '5', 'Cem changes to 5 before Dora rated');
select is((select count(*)::int from public.day_ratings where user_id = :'c'), 1, 'still one row per user and day');
select tests.clear_auth();

-- Limits: five appreciations a day for free, unlimited for premium.
select tests.authenticate_as(:'a');
select lives_ok($$select public.send_appreciation('one')$$, 'appreciation 1 of 5 (free)');
select lives_ok($$select public.send_appreciation('two')$$, 'appreciation 2 of 5 (free)');
select lives_ok($$select public.send_appreciation('three')$$, 'appreciation 3 of 5 (free)');
select lives_ok($$select public.send_appreciation('four')$$, 'appreciation 4 of 5 (free)');
select lives_ok($$select public.send_appreciation('five')$$, 'appreciation 5 of 5 (free)');
select throws_ok($$select public.send_appreciation('six')$$, 'P0001', 'FLOVE:LIMIT_REACHED:appreciations',
  'the sixth appreciation of the day is refused without premium');
select throws_ok($$select public.send_appreciation('   ')$$, 'P0001', 'FLOVE:INVALID:body', 'an empty appreciation is refused');
select tests.clear_auth();

update public.couples set premium_source = 'test' where id = :'cpl';
select tests.authenticate_as(:'a');
select lives_ok($$select public.send_appreciation('six, with premium')$$, 'premium couples have no appreciation limit');
select tests.clear_auth();

-- Hearting: only the recipient, once.
select tests.authenticate_as(:'b');
select cmp_ok((select count(*)::int from public.appreciations where from_user = :'a'), '>=', 1,
  'Ben sees Ada''s appreciations');
select is(public.heart_appreciation((select id from public.appreciations where from_user = :'a' order by created_at limit 1)), true,
  'Ben hearts the first appreciation');
select is(public.heart_appreciation((select id from public.appreciations where from_user = :'a' order by created_at limit 1)), false,
  'hearting twice changes nothing');
select tests.clear_auth();

select tests.authenticate_as(:'a');
select throws_ok(format($$select public.heart_appreciation(%L::uuid)$$, (select id from public.appreciations where from_user = :'a' order by created_at limit 1)),
  'P0001', 'FLOVE:FORBIDDEN', 'the sender cannot heart their own appreciation');
select tests.clear_auth();

-- Nudges: 30 seconds apart, 20 a day.
select tests.authenticate_as(:'a');
select is((public.send_nudge() ->> 'sent_today')::int, 1, 'the first nudge is sent');
select throws_ok($$select public.send_nudge()$$, 'P0001', 'FLOVE:LIMIT_REACHED:nudge_pace', 'a second nudge within 30 seconds is refused');
select tests.clear_auth();

update public.nudges set created_at = now() - interval '1 hour' where from_user = :'a';
insert into public.nudges (couple_id, from_user, day, created_at)
select :'cpl', :'a', private_day.day, now() - interval '2 hours'
from (select private.couple_day_at(:'cpl', now()) as day) private_day, generate_series(1, 18);
select tests.authenticate_as(:'a');
select is((public.send_nudge() ->> 'sent_today')::int, 20, 'the twentieth nudge of the day is sent');
select tests.clear_auth();
update public.nudges set created_at = now() - interval '1 hour' where from_user = :'a';
select tests.authenticate_as(:'a');
select throws_ok($$select public.send_nudge()$$, 'P0001', 'FLOVE:LIMIT_REACHED:nudges', 'the 21st nudge of the day is refused');
select tests.clear_auth();

-- Ritual reminder: Eve's reminder time is now (UTC); Finn rated first, so Eve gets the reminder with the partner copy.
select tests.authenticate_as(:'f');
select public.rate_day(3, null, null);
select tests.clear_auth();

select tests.authenticate_as(:'e');
select public.set_notification_prefs('{}'::jsonb, null, null,
  (extract(hour from now() at time zone 'UTC') * 60 + extract(minute from now() at time zone 'UTC'))::int);
select tests.clear_auth();
select is(private.send_ritual_reminders() >= 1, true, 'the reminder job sends to Eve, who has not rated');
select is((select count(*)::int from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'e'), 1,
  'exactly one reminder row for Eve');
select is((select body_key from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'e'),
  'notif_ritual_reminder_partner_body', 'Finn already rated, so the reminder says Finn is waiting');
select private.send_ritual_reminders();
select is((select count(*)::int from public.notification_outbox where kind = 'ritual_reminder' and user_id = :'e'), 1,
  'the reminder is not sent twice on the same day');

-- Feed and push: moods and ratings show in the feed, and no payload holds a hidden value.
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'mood_set'), 0, 'rating the day writes no mood_set to the feed');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'day_rated'), 2, 'both day_rated events are in the feed');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and payload::text like '%rating%'), 0,
  'no feed payload carries a rating (hidden values never leave the server)');
select is((select count(*)::int from public.notification_outbox where kind = 'mood_set' and user_id = :'b'), 0,
  'a mood passed to rate_day is ignored: no mood push');

-- Strangers see nothing and cannot act.
select tests.authenticate_as(:'x');
select is((select count(*)::int from public.moods where couple_id = :'cpl'), 0, 'a stranger sees none of the couple''s moods');
select throws_ok($$select public.tonight_state()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'a stranger has no Tonight state');
select tests.clear_auth();

select * from finish();
rollback;

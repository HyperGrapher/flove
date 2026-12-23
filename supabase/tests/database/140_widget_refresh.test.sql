-- M18: silent messages that keep the home-screen widgets fresh (20261231200000_widget_refresh.sql).
begin;
select plan(17);

select tests.create_user('wr-a@example.test', 'Ada') as a \gset
select tests.create_user('wr-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
-- since the M18 review only a phone with a widget is woken (142_widget_review)
insert into public.push_tokens (user_id, token, widgets) values (:'b', 'token-of-ben-0001', true);

create function pg_temp.refreshes(p_user uuid, p_type text) returns int language sql as $$
  select count(*)::int from public.notification_outbox
  where user_id = p_user and kind = 'refresh' and body_args ->> 'type' = p_type $$;

-- A visible push wakes the phone: no second message.
select tests.authenticate_as(:'a');
select public.set_mood('tired');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'mood_set'), 1, 'a feeling is pushed');
select is(pg_temp.refreshes(:'b', 'mood_set'), 0, 'and needs no refresh beside it');

-- "Stop sharing" shows nothing, but the widget must hear it.
select tests.authenticate_as(:'a');
select public.clear_mood();
select tests.clear_auth();
select is(pg_temp.refreshes(:'b', 'mood_cleared'), 1, 'a feeling that ends refreshes the partner''s phone');
select is((select silent from public.notification_outbox where user_id = :'b' and kind = 'refresh'), true, 'silently');
select is((select open_link from public.notification_outbox where user_id = :'b' and kind = 'refresh'), null, 'it opens nothing');
select is((select count(*)::int from public.notification_outbox where user_id = :'a'), 0, 'the one who did it gets nothing');

-- A type that is switched off stays quiet, and the widget still follows.
insert into public.notification_prefs (user_id, types) values (:'b', '{"mood_set": false, "nudge_sent": false}');
select tests.authenticate_as(:'a');
select public.set_mood('happy');
select public.send_nudge();
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'mood_set' and status <> 'skipped'), 1,
  'no new visible push for the feeling');
select is(pg_temp.refreshes(:'b', 'mood_set'), 1, 'but a refresh');
select is(pg_temp.refreshes(:'b', 'nudge_sent'), 1, 'and one for the heart');

-- Only the first answer of a day is pushed; the later ones refresh.
select private.emit(:'cpl', :'a', 'question_answered', 'question', gen_random_uuid(), '{}'::jsonb);
select private.emit(:'cpl', :'a', 'question_answered', 'question', gen_random_uuid(), '{}'::jsonb);
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind = 'question_answered'), 1, 'one push for the first answer');
select is(pg_temp.refreshes(:'b', 'question_answered'), 1, 'a refresh for the second');

-- Dates we spend together.
select tests.authenticate_as(:'a');
select public.create_event('Dinner', null, now() + interval '3 days', null, false, 'date', true, 'none', 'both', '{}') as dinner \gset
select public.delete_event(:'dinner');
select tests.clear_auth();
select is(pg_temp.refreshes(:'b', 'event_created'), 0, 'a new date is pushed visibly');
select is(pg_temp.refreshes(:'b', 'event_changed'), 1, 'a removed one refreshes the countdown');

-- What no widget shows sends nothing.
select private.emit(:'cpl', :'a', 'appreciation_hearted', null, null, '{}'::jsonb);
select is(pg_temp.refreshes(:'b', 'appreciation_hearted'), 0, 'other events refresh nothing');

-- Nobody to wake.
delete from public.push_tokens where user_id = :'b';
select tests.authenticate_as(:'a');
select public.clear_mood();
select tests.clear_auth();
select is(pg_temp.refreshes(:'b', 'mood_cleared'), 1, 'without a phone nothing is queued');

-- Someone who left the couple hears nothing.
insert into public.push_tokens (user_id, token, widgets) values (:'b', 'token-of-ben-0002', true);
update public.couple_members set left_at = now() where couple_id = :'cpl' and user_id = :'b';
select private.emit(:'cpl', :'a', 'mood_cleared', null, null, '{}'::jsonb, true);
select is(pg_temp.refreshes(:'b', 'mood_cleared'), 1, 'nor for someone who left');
select ok(not has_function_privilege('authenticated', 'private.enqueue_widget_refresh()', 'execute'), 'clients cannot call it');

select * from finish();
rollback;

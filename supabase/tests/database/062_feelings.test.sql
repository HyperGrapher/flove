-- M09 review 2026-12-19: Share your feeling (docs/reviews/review-M09-2026-12-19.md). A feeling is active for 12 hours
-- or until the next couple day starts, whichever comes first; Rate the day has no mood.
begin;
select plan(27);

select tests.create_user('fl-a@example.test', 'Ada') as a \gset
select tests.create_user('fl-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.create_user('fl-x@example.test', 'Xena') as x \gset
select tests.create_user('fl-t@example.test', 'Tess') as t \gset
update public.profiles set timezone = 'UTC' where id in (:'a', :'b');
-- the couple day starts at 03:00 UTC
update public.couples set timezone = 'UTC', day_start = 180 where id = :'cpl';
update public.profiles set is_tester = true where id = :'t';

-- Nobody shares yet.
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner', 'null'::jsonb, 'Ben sees no feeling from Ada yet');
select tests.clear_auth();

-- Ada shares: Ben's state shows it, with an expiry.
select tests.authenticate_as(:'a');
select public.set_mood('tired');
select is(public.feelings_state() -> 'mine' ->> 'mood', 'tired', 'Ada sees her own feeling');
select tests.clear_auth();
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner' ->> 'mood', 'tired', 'Ben sees Ada''s feeling');
select ok((public.feelings_state() -> 'partner' ->> 'expires_at')::timestamptz > now(), 'the feeling expires in the future');
select ok((public.feelings_state() -> 'partner' ->> 'expires_at')::timestamptz <= clock_timestamp() + interval '12 hours', 'at most 12 hours from now');
select tests.clear_auth();

-- Push: one per share, with the mood in the arguments; a new mood replaces the notification (same collapse key).
select is((select count(*)::int from public.notification_outbox where kind = 'mood_set' and user_id = :'b'), 1, 'Ben gets one push');
select is((select body_args ->> 'mood' from public.notification_outbox where kind = 'mood_set' and user_id = :'b'), 'tired',
  'the push arguments carry the mood');
select is((select body_args ->> 'name' from public.notification_outbox where kind = 'mood_set' and user_id = :'b'), 'Ada',
  'and the sender''s name');
select tests.authenticate_as(:'a');
select public.set_mood('excited');
select tests.clear_auth();
select is((select count(distinct collapse_key)::int from public.notification_outbox where kind = 'mood_set' and user_id = :'b'), 1,
  'both pushes share one collapse key, so the second replaces the first');
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner' ->> 'mood', 'excited', 'a new mood replaces the old one');
select tests.clear_auth();

-- Rate the day has no mood.
select tests.authenticate_as(:'a');
select public.rate_day(4, 'fine', 'sad');
select is((select count(*)::int from public.moods where user_id = :'a' and mood = 'sad'), 0, 'rate_day writes no mood row');
select is((select mood from public.day_ratings where user_id = :'a'), null, 'and no mood on the rating');
select is(public.tonight_state() ? 'partner_mood', false, 'tonight_state has no partner_mood');
select is(public.tonight_state() ? 'my_mood', false, 'and no my_mood');
select tests.clear_auth();

-- Stop sharing: ends it, no push, silent event.
select tests.authenticate_as(:'a');
select is(public.clear_mood() -> 'mine', 'null'::jsonb, 'clear_mood ends my feeling');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where kind = 'mood_cleared'), 0, 'clearing sends no push');
select is((select count(*)::int from public.feed_events where couple_id = :'cpl' and type = 'mood_cleared' and silent), 1,
  'the clear is one silent event');
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner', 'null'::jsonb, 'Ben sees nothing again');
select tests.clear_auth();

-- Expiry: 13 hours old, and from before the couple day start.
insert into public.moods (couple_id, user_id, mood, created_at)
values (:'cpl', :'a', 'calm', now() - interval '13 hours');
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner', 'null'::jsonb, 'a feeling 13 hours old is not active');
select tests.clear_auth();
delete from public.moods where user_id = :'a';
-- one minute before the current couple day started: shared yesterday, so never active today
insert into public.moods (couple_id, user_id, mood, created_at)
values (:'cpl', :'a', 'calm', private.couple_next_day_start_at(:'cpl', now()) - interval '1 day' - interval '1 minute');
select tests.authenticate_as(:'b');
select is(public.feelings_state() -> 'partner', 'null'::jsonb, 'a feeling from before the couple day start is not active');
select tests.clear_auth();

-- Ask how they are: one push, once an hour.
select tests.authenticate_as(:'b');
select is(public.ask_feeling(), true, 'Ben asks Ada how she is');
select throws_ok($$select public.ask_feeling()$$, 'P0001', 'FLOVE:LIMIT_REACHED:ask_pace', 'a second ask within the hour is refused');
select tests.clear_auth();
select is((select open_link from public.notification_outbox where kind = 'feeling_asked' and user_id = :'a'), 'flove://open/feeling',
  'the ask push opens the feeling sheet');

-- A stranger reads nothing; the bot shares and asks.
select tests.authenticate_as(:'x');
select throws_ok($$select public.feelings_state()$$, 'P0001', 'FLOVE:NOT_PAIRED', 'a stranger has no feelings state');
select tests.clear_auth();

select tests.authenticate_as(:'t');
select public.dev_create_partner() ->> 'bot_id' as bot \gset
select ok((public.dev_partner_status() -> 'pending') ? 'share_feeling', 'the bot has a feeling to share');
select is(public.dev_partner_act('share_feeling', '{"mood": "miss_you"}'::jsonb) ->> 'result', 'ok', 'the bot shares a feeling');
select is(public.feelings_state() -> 'partner' ->> 'mood', 'miss_you', 'I see the bot''s feeling');
select tests.clear_auth();

select * from finish();
rollback;

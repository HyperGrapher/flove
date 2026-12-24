-- M20: always sharing, a trip that switches my mode and back, and the pushes on the way (docs/design/06-location.md §3).
begin;
select plan(49);
select tests.create_user('way-a@example.test', 'Ada') as a \gset
select tests.create_user('way-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
update public.couples set premium_source = 'test' where id = :'cpl';
create function tests.pushes(p_user uuid, p_kind text) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.push(p_user uuid, p_kind text) returns jsonb language sql security definer as $$
  select to_jsonb(o) from public.notification_outbox o where o.user_id = p_user and o.kind = p_kind limit 1 $$;
create function tests.shown(p_type text) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where type = p_type and not silent $$;
create function tests.lasts(p_user uuid) returns interval language sql security definer as $$
  select expires_at - now() from public.live_locations where user_id = p_user $$;
create function tests.time_up(p_user uuid) returns void language sql security definer as $$
  update public.location_consent set trip_until = now() - interval '1 minute' where user_id = p_user $$;
create function tests.cleanup() returns void language sql security definer as $$ select private.location_cleanup() $$;
create function tests.quiet(p_user uuid) returns void language sql security definer as $$
  insert into public.notification_prefs (user_id, quiet_start, quiet_end)
  select p_user, (m + 1380) % 1440, (m + 60) % 1440
  from (select extract(hour from t)::int * 60 + extract(minute from t)::int as m
        from (select now() at time zone p.timezone as t from public.profiles p where p.id = p_user) x) y
  on conflict (user_id) do update set quiet_start = excluded.quiet_start, quiet_end = excluded.quiet_end $$;
create function tests.later() returns void language sql security definer as $$
  -- everything so far was an hour ago: one transaction has only one now()
  update public.location_consent set places_closed_at = places_closed_at - interval '1 hour';
  update public.feed_events set created_at = created_at - interval '1 hour' where type = 'trip_started' $$;
grant execute on all functions in schema tests to anon, authenticated;

-- Always
select tests.authenticate_as(:'b');
select public.set_location_consent(true);
select tests.authenticate_as(:'a');
select is(public.set_location_consent(true, 'always') #>> '{me,mode}', 'always', 'Ada shares always');
select is(public.report_location(52.5000, 13.4, 10), true, 'her position is taken');
select is(tests.lasts(:'a'), interval '7 days', 'and stays for a week');
select is(public.location_state() #>> '{partner,mode}', 'live', 'Ben''s own choice is his');
select tests.authenticate_as(:'b');
select is(public.location_state() #>> '{partner,mode}', 'always', 'he sees that hers is always on');
select is(public.report_location(52.5450, 13.4, 10), true, 'Ben is 5 km north');

-- The trip switches my mode and nobody else's
select tests.authenticate_as(:'a');
select lives_ok($$select public.start_on_my_way()$$, 'Ada sets off');
select is(tests.pushes(:'b', 'trip_started'), 1, 'Ben hears that she is on the way');
select is((tests.push(:'b', 'trip_started') ->> 'silent')::boolean, false, 'with a notification');
select is(tests.push(:'b', 'trip_started') ->> 'open_link', 'flove://open/map', 'that opens the map');
select is(tests.pushes(:'a', 'trip_started'), 0, 'her own phone is not told');
select is(public.location_state() #>> '{me,mode}', 'on_my_way', 'now she shares a trip');
select is(public.location_state() #>> '{me,mode_after}', 'always', 'and goes back to always');
select is(public.location_state() #>> '{partner,mode}', 'live', 'Ben still shares as he chose');
select public.start_on_my_way();
select is(public.location_state() #>> '{me,mode_after}', 'always', 'starting twice does not forget it');
select is(tests.pushes(:'b', 'trip_started'), 1, 'nor tell him twice');
select public.report_location(52.5000, 13.4, 10);
select is(tests.pushes(:'b', 'trip_near'), 0, '5 km away is not near');
select public.report_location(52.5380, 13.4, 10);
select is(tests.pushes(:'b', 'trip_near'), 1, '780 m away is');
select is((tests.push(:'b', 'trip_near') ->> 'silent')::boolean, false, 'with a notification');
select is(tests.push(:'b', 'trip_near') ->> 'open_link', 'flove://open/map', 'that opens the map');
select is(tests.shown('trip_near'), 0, 'but no row in the feed');
select public.report_location(52.5400, 13.4, 10);
select is(tests.pushes(:'b', 'trip_near'), 1, 'told once');
select isnt(public.location_state() #>> '{me,trip_until}', null, 'still on the way');
select is(public.report_location(52.5447, 13.4, 10), true, '33 m away');
select is(tests.pushes(:'b', 'trip_arrived'), 1, 'Ben hears that she is there');
select is((tests.push(:'b', 'trip_arrived') ->> 'silent')::boolean, false, 'with a notification');
select is(tests.push(:'b', 'trip_arrived') ->> 'collapse_key', tests.push(:'b', 'trip_near') ->> 'collapse_key', 'in place of "almost there"');
select is(tests.shown('trip_arrived'), 1, 'and it is in the feed');
select is(public.location_state() #>> '{me,trip_until}', null, 'the trip is over');
select is(public.location_state() #>> '{me,mode}', 'always', 'and she shares always again');
select isnt(public.location_state() #>> '{me,position}', null, 'with her last position');
select is(tests.pushes(:'a', 'trip_arrived'), 0, 'her own phone is not told');

-- A trip that starts together ends without a word
select public.start_on_my_way();
select public.report_location(52.5450, 13.4, 10);
select is(public.location_state() #>> '{me,trip_until}', null, 'already together');
select is(tests.pushes(:'b', 'trip_arrived'), 1, 'which is no news');
select is(tests.pushes(:'b', 'trip_started'), 1, 'and neither was setting off');

-- Other ends
select public.start_on_my_way();
select public.stop_on_my_way();
select is(public.location_state() #>> '{me,mode}', 'always', 'stopping goes back too');
select public.start_on_my_way();
select public.pause_location(true);
select is(public.location_state() #>> '{me,mode}', 'always', 'and so does a pause');
select public.pause_location(false);
select public.start_on_my_way();
select tests.time_up(:'a');
select is(public.location_state() #>> '{me,mode}', 'always', 'time is up: always again at once');
select is(public.report_location(52.5000, 13.4, 10), true, 'and her position is still taken');
select tests.cleanup();
select is(public.location_state() #>> '{me,mode}', 'always', 'the clean-up agrees');
select public.start_on_my_way();
select is(public.set_location_consent(true, 'live') #>> '{me,mode}', 'live', 'choosing a mode on the way counts');
select is(public.location_state() #>> '{me,trip_until}', null, 'and ends the trip');
select public.start_on_my_way();
select public.set_location_consent(true, 'on_my_way');
select isnt(public.location_state() #>> '{me,trip_until}', null, 'choosing "only on my way" keeps it');
select public.stop_on_my_way();
select is(public.location_state() #>> '{me,mode}', 'on_my_way', 'and stays there');
select is(public.location_state() #>> '{me,position}', null, 'without a position');

-- Phones that are not sure where they are; quiet hours
select tests.clear_auth();
select tests.later();
select tests.quiet(:'b');
select tests.authenticate_as(:'b');
select public.report_location(52.5450, 13.4, 60);
select tests.authenticate_as(:'a');
select public.start_on_my_way();
select public.report_location(52.5000, 13.4, 10);
select public.report_location(52.5435, 13.4, 60);
select isnt(public.location_state() #>> '{me,trip_until}', null, '167 m is not together, however unsure they are');
select is(tests.pushes(:'b', 'trip_near'), 2, 'only near');
select public.report_location(52.5441, 13.4, 60);
select is(public.location_state() #>> '{me,trip_until}', null, '100 m is, when both are unsure by 60 m');
select tests.clear_auth();
select is((select count(*)::int from public.notification_outbox where user_id = :'b' and kind like 'trip_%' and quiet and not silent), 3,
  'in quiet hours the pushes come without a sound');
select * from finish();
rollback;

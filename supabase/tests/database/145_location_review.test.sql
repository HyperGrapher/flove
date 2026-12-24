-- Review M20 2026-12-24: old positions and "together" (H2), arrivals nobody ended (M2), renaming (M6), grants (L2), pace (L12).
begin;
select plan(45);
select tests.create_user('rev-a@example.test', 'Ada') as a \gset
select tests.create_user('rev-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b') as cpl \gset
update public.couples set premium_source = 'test' where id = :'cpl';
create function tests.pushes(p_user uuid, p_kind text) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind = p_kind $$;
-- somebody's last position gets older
create function tests.seen(p_user uuid, p_ago interval) returns void language sql security definer as $$
  update public.live_locations set updated_at = now() - p_ago where user_id = p_user $$;
-- everything that happened so far was a while ago
create function tests.later(p_ago interval) returns void language sql security definer as $$
  update public.feed_events set created_at = created_at - p_ago;
  update public.place_events set created_at = created_at - p_ago;
  update public.location_consent set places_closed_at = places_closed_at - p_ago;
  update public.places set closed_at = closed_at - p_ago $$;
create function tests.premium(p_couple uuid, p_source text, p_until timestamptz default null) returns void language sql security definer as $$
  update public.couples set premium_source = p_source, premium_until = p_until where id = p_couple $$;
create function tests.events(p_place uuid) returns int language sql security definer as $$
  select count(*)::int from public.place_events where place_id = p_place $$;
create function tests.cleanup() returns void language sql security definer as $$ select private.location_cleanup() $$;
grant execute on all functions in schema tests to anon, authenticated;

select tests.authenticate_as(:'b');
select public.set_location_consent(true);
select tests.authenticate_as(:'a');
select public.set_location_consent(true);
select public.report_location(52.5000, 13.4, 10);
select tests.authenticate_as(:'b');
select public.report_location(52.5000, 13.4, 10);

-- H2: Ben was last seen at our home three days ago
select tests.seen(:'b', interval '3 days');
select tests.authenticate_as(:'a');
select public.start_on_my_way();
select is(tests.pushes(:'b', 'trip_started'), 1, 'H2: a three-day-old spot is not "together": Ben hears it');
select public.report_location(52.5000, 13.4, 10);
select isnt(public.location_state() #>> '{me,trip_until}', null, 'H2: the trip goes on after the first report');
select public.report_location(52.5180, 13.4, 10);
select public.report_location(52.5000, 13.4, 10);
select isnt(public.location_state() #>> '{me,trip_until}', null, 'H2: passing a spot from three days ago ends nothing');
select is(tests.pushes(:'b', 'trip_near') + tests.pushes(:'b', 'trip_arrived'), 0, 'H2: and tells nothing');
select public.stop_on_my_way();

-- an hour ago
select tests.seen(:'b', interval '1 hour');
select tests.later(interval '1 hour');
select public.start_on_my_way();
select is(tests.pushes(:'b', 'trip_started'), 2, 'H2: an hour is too old as well');
select public.report_location(52.5000, 13.4, 10);
select isnt(public.location_state() #>> '{me,trip_until}', null, 'H2: the trip goes on beside the old spot');
select public.report_location(52.5015, 13.4, 10);
select public.report_location(52.5000, 13.4, 10);
select isnt(public.location_state() #>> '{me,trip_until}', null, 'H2: also when a reading jumps 170 metres');
select public.report_location(52.5180, 13.4, 10);
select is(tests.pushes(:'b', 'trip_near'), 0, '2 km away');
select public.report_location(52.5050, 13.4, 10);
select is(tests.pushes(:'b', 'trip_near'), 1, 'D-322: coming back is "almost there", also while his Flove is closed');
select public.report_location(52.5000, 13.4, 10);
select is(public.location_state() #>> '{me,trip_until}', null, 'D-322: and there the trip ends');
select is(tests.pushes(:'b', 'trip_arrived'), 1, 'D-322: which he hears');

-- both fresh, side by side
select tests.seen(:'b', interval '9 minutes');
select tests.later(interval '1 hour');
select public.start_on_my_way();
select is(tests.pushes(:'b', 'trip_started'), 2, 'nine minutes ago is together: no news');
select public.report_location(52.5000, 13.4, 10);
select is(public.location_state() #>> '{me,trip_until}', null, 'and the trip ends at once');
select is(tests.pushes(:'b', 'trip_arrived'), 1, 'without a word');

-- L12
select tests.seen(:'b', interval '3 days');
select public.start_on_my_way();
select public.stop_on_my_way();
select public.start_on_my_way();
select public.stop_on_my_way();
select is(tests.pushes(:'b', 'trip_started'), 3, 'L12: on, off, on rings once');
select tests.later(interval '11 minutes');
select public.start_on_my_way();
select is(tests.pushes(:'b', 'trip_started'), 4, 'L12: and again after ten minutes');
select public.stop_on_my_way();

-- M2: Ada wants to know when Ben is at work
select public.create_place('Work', 52.5, 13.4, 200, 'work') as work \gset
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'Ben arrives');
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,at_place,id}', :'work', 'Ada reads it');
select tests.authenticate_as(:'b');
select public.pause_location(true);
select public.pause_location(false);
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,at_place}', null, 'M2: after his pause nobody knows');
select tests.later(interval '10 minutes');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '15 minutes'), false, 'M2: news from before the pause comes too late');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'M2: the next arrival is told');
select is(public.report_place_event(:'work', 'arrive', now()), false, 'but not twice');
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,at_place,id}', :'work', 'at work again');
select public.pause_location(true);
select public.pause_location(false);
select is(public.location_state() #>> '{partner,at_place}', null, 'M2: her own pause takes the circles away as well');
select is(tests.events(:'work'), 2, 'M2: the events stay');

select tests.later(interval '10 minutes');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'arrives');
select tests.premium(:'cpl', 'none');
select tests.premium(:'cpl', 'test');
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,at_place}', null, 'M2: premium that ended closes it');

select tests.later(interval '10 minutes');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'arrives');
select tests.clear_auth();
select tests.premium(:'cpl', 'play', now() + interval '1 day');
alter table public.couples disable trigger couples_location_premium;
select tests.premium(:'cpl', 'play', now() - interval '1 minute');
alter table public.couples enable trigger couples_location_premium;
select tests.cleanup();
select tests.premium(:'cpl', 'test');
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,at_place}', null, 'M2: also a subscription that ran out by itself');

select tests.later(interval '10 minutes');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'arrives');
select tests.authenticate_as(:'a');

-- M6
select public.update_place(:'work', 'Office', 52.500000000001, 13.400000000001, 200, 'work');
select is((select p.lat from public.places p where p.id = :'work'), 52.5::double precision, 'M6: a new name keeps the exact spot');
select is((select p.name from public.places p where p.id = :'work'), 'Office', 'M6: and is a new name');
select is(public.location_state() #>> '{partner,at_place,id}', :'work', 'M6: and he is still there');
select public.update_place(:'work', 'Office', 52.5, 13.4, 200, 'work', false);
select public.update_place(:'work', 'Office', 52.5, 13.4, 200, 'work', true);
select is(public.location_state() #>> '{partner,at_place}', null, 'M2: a place that was switched off starts anew');
select tests.later(interval '10 minutes');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'arrive', now() - interval '1 minute'), true, 'M2: and tells the next arrival');
select tests.authenticate_as(:'a');
select public.update_place(:'work', 'Office', 52.5010, 13.4, 200, 'work');
select is((select p.lat from public.places p where p.id = :'work'), 52.5010::double precision, '111 metres is another spot');
select is(public.location_state() #>> '{partner,at_place}', null, 'where nobody has arrived yet');

-- M1, Burak's decision: places go on while somebody shares only trips
select tests.authenticate_as(:'b');
select public.set_location_consent(true, 'on_my_way');
select is(jsonb_array_length(public.location_state() -> 'watch'), 1, 'M1: his phone still looks out for the place');
select is(public.report_place_event(:'work', 'arrive', now()), true, 'M1: and tells the arrival');

-- L2
reset role;
select is((select count(*)::int from pg_proc p join pg_namespace n on n.oid = p.pronamespace
           where n.nspname in ('public', 'private') and p.prorettype <> 'trigger'::regtype
             and (p.proname ~ '(location|place|on_my_way|share_mode|trip_|positions|metres)')
             and has_function_privilege('anon', p.oid, 'execute')), 0, 'L2: nothing about location without a sign-in');
select ok(has_function_privilege('authenticated', 'public.create_place(text, double precision, double precision, int, text)', 'execute'), 'L2: we may make places');
select ok(has_function_privilege('authenticated', 'public.update_place(uuid, text, double precision, double precision, int, text, boolean)', 'execute'), 'L2: and change them');
select ok(not has_function_privilege('authenticated', 'private.check_place(text, text, double precision, double precision, int)', 'execute'), 'L2: the check stays inside');
select ok(not has_function_privilege('authenticated', 'private.trip_progress(uuid, uuid)', 'execute'), 'and so does the trip');
select ok(not has_function_privilege('authenticated', 'private.forget_positions(uuid)', 'execute'), 'and forgetting');
select * from finish();
rollback;

-- M20: who sees a position and when it is gone, places, and their pushes (docs/design/06-location.md §9).
begin;
select plan(99);

select tests.create_user('loc-a@example.test', 'Ada') as a \gset
select tests.create_user('loc-b@example.test', 'Ben') as b \gset
select tests.create_user('loc-c@example.test', 'Cem') as c \gset
select tests.create_user('loc-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset

create function tests.premium(p_couple uuid, p_source text, p_until timestamptz default null) returns void language sql security definer as $$
  update public.couples set premium_source = p_source, premium_until = p_until where id = p_couple $$;
create function tests.rows(p_user uuid) returns int language sql security definer as $$
  select count(*)::int from public.live_locations where user_id = p_user $$;
create function tests.age(p_user uuid, p_by interval) returns void language sql security definer as $$
  update public.live_locations set updated_at = updated_at - p_by, expires_at = expires_at - p_by where user_id = p_user $$;
create function tests.asked(p_user uuid, p_at timestamptz) returns void language sql security definer as $$
  update public.location_consent set asked_at = p_at where user_id = p_user $$;
create function tests.events(p_couple uuid, p_type text) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where couple_id = p_couple and type = p_type $$;
create function tests.last_push(p_user uuid, p_kind text) returns jsonb language sql security definer as $$
  select to_jsonb(o) from public.notification_outbox o join public.feed_events e on e.id = o.feed_event_id
  where o.user_id = p_user and o.kind = p_kind order by o.created_at desc, e.ctid desc limit 1 $$;
create function tests.cleanup() returns void language sql security definer as $$ select private.location_cleanup() $$;
create function tests.config(p_value jsonb) returns void language sql security definer as $$
  update public.app_config set value = p_value where key = 'places_enabled' $$;
create function tests.loud_nos(p_user uuid) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox o join public.feed_events e on e.id = o.feed_event_id
  where o.user_id = p_user and o.kind = 'location_consent_changed' and e.payload ->> 'on' = 'false' and not o.silent $$;
create function tests.later() returns void language sql security definer as $$
  -- everything so far was an hour ago: one transaction has only one now()
  update public.location_consent set places_closed_at = places_closed_at - interval '1 hour';
  update public.feed_events set created_at = created_at - interval '1 hour' where type = 'trip_started' $$;
grant execute on all functions in schema tests to anon, authenticated;

-- Premium and consent -------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is(public.location_state() ->> 'active', 'false', 'nothing is on at first');
select is(public.location_state() #>> '{me,consented}', 'false', 'and nobody said yes');
select throws_ok($$select public.set_location_consent(true)$$, 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'yes needs premium');
select lives_ok($$select public.set_location_consent(false)$$, 'no does not');
select is(tests.events(:'cpl', 'location_consent_changed'), 0, 'a no that changes nothing tells nobody');
select throws_ok($$select public.create_place('Home', 52.5, 13.4)$$, 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'places need premium');
select tests.clear_auth();
select tests.premium(:'cpl', 'test');
select tests.premium(:'other', 'test');

select tests.authenticate_as(:'a');
select throws_ok($$select public.set_location_consent(true, 'sometimes')$$, 'P0001', 'FLOVE:INVALID:mode', 'only the three modes');
select throws_ok($$select public.pause_location(true)$$, 'P0001', 'FLOVE:CONFLICT', 'nothing to pause');
select is(public.set_location_consent(true, 'live') ->> 'active', 'false', 'one yes is not enough');
select is(public.report_location(52.5, 13.4, 10), false, 'and stores no position');
select is(tests.rows(:'a'), 0, 'really none');
select throws_ok($$select public.start_on_my_way()$$, 'P0001', 'FLOVE:CONFLICT', 'nor a trip');
select is(tests.last_push(:'b', 'location_consent_changed') ->> 'title_key', 'notif_location_asked_title', 'Ben is asked');
select is(tests.last_push(:'b', 'location_consent_changed') ->> 'open_link', 'flove://open/location', 'on the Location screen');
select is((tests.last_push(:'b', 'location_consent_changed') ->> 'silent')::boolean, false, 'with a notification');
select throws_ok($$select public.ask_location_consent()$$, 'P0001', 'FLOVE:LIMIT_REACHED:ask_pace', 'a reminder waits 12 hours');
select tests.asked(:'a', now() - interval '13 hours');
select lives_ok($$select public.ask_location_consent()$$, 'then it goes out');
select is(tests.events(:'cpl', 'location_consent_changed'), 2, 'as a second row');

select tests.authenticate_as(:'b');
select is(public.location_state() ->> 'asked', 'true', 'Ben sees the question');
select is(public.location_state() #>> '{partner,consented}', 'true', 'and that Ada said yes');
select tests.asked(:'a', now() - interval '1 minute');
select is(public.set_location_consent(false) ->> 'asked', 'false', '"Not now" closes the question');
select is(tests.events(:'cpl', 'location_consent_changed'), 2, 'without telling Ada');
select is(public.set_location_consent(true) ->> 'active', 'true', 'two yeses start it');
select is(tests.last_push(:'a', 'location_consent_changed') ->> 'title_key', 'notif_location_on_title', 'and Ada hears that');
select throws_ok($$select public.ask_location_consent()$$, 'P0001', 'FLOVE:CONFLICT', 'nothing left to ask');

-- Positions -----------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is(public.report_location(52.5, 13.4, 12, 64), true, 'Ada''s position is stored');
select throws_ok($$select public.report_location(95, 13.4, 12)$$, 'P0001', 'FLOVE:INVALID:position', 'but not a wrong one');
select is(public.report_location(52.51, 13.41, 9, 63), true, 'the next one');
select is(tests.rows(:'a'), 1, 'replaces it: no history');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.live_locations), 1, 'Ben can read it');
select is((public.location_state() #>> '{partner,position,lat}')::float8, 52.51::float8, 'the latest one');
select is(public.location_state() #>> '{partner,position,battery}', '63', 'with the battery');
select throws_ok($$update public.live_locations set lat = 1$$, '42501', null, 'nobody writes the table directly');
select throws_ok($$update public.location_consent set consented = true$$, '42501', null, 'nor the consent');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.live_locations), 0, 'another couple sees nothing');
select is((select count(*)::int from public.location_consent), 0, 'not even who said yes');
select tests.authenticate_anon();
select throws_ok($$select * from public.live_locations$$, '42501', null, 'nor does a stranger');

-- expired
select tests.age(:'a', interval '8 days');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.live_locations), 0, 'a position from last week is hidden');
select tests.cleanup();
select is(tests.rows(:'a'), 0, 'and soon deleted');

-- paused, by either of us
select tests.authenticate_as(:'a');
select public.report_location(52.5, 13.4, 12);
select tests.authenticate_as(:'b');
select public.report_location(52.6, 13.5, 12);
select is(public.pause_location(true) ->> 'active', 'false', 'Ben pauses');
select is(tests.rows(:'b'), 0, 'which deletes his position');
select is((select count(*)::int from public.live_locations), 0, 'and he does not see Ada''s either');
select is(public.report_location(52.6, 13.5, 12), false, 'while paused nothing is stored');
select tests.authenticate_as(:'a');
select is(public.location_state() #>> '{partner,paused}', 'true', 'Ada sees "paused"');
select is((select count(*)::int from public.feed_events where type = 'location_changed' and not silent), 0, 'and nothing in the feed');
select is((tests.last_push(:'a', 'location_changed') ->> 'silent')::boolean, true, 'only her phone is woken');
select is(public.report_location(52.5, 13.4, 12), false, 'her position is not taken while he pauses');
select tests.authenticate_as(:'b');
select is(public.pause_location(false) ->> 'active', 'true', 'on again');

-- on my way
select is(public.set_location_consent(true, 'on_my_way') #>> '{me,mode}', 'on_my_way', 'Ben shares only trips now');
select is(public.report_location(52.6, 13.5, 12), false, 'so nothing outside a trip');
select is(public.start_on_my_way(), now() + interval '8 hours', 'a trip lasts eight hours at most');
select is(public.report_location(52.6, 13.5, 12, null, now() + interval '9 hours'), true, 'now it is stored');
select is((select expires_at from public.live_locations where user_id = :'b'), now() + interval '8 hours', 'never longer than the trip');
select tests.authenticate_as(:'a');
select isnt(public.location_state() #>> '{partner,trip_until}', null, 'Ada sees the trip');
select tests.authenticate_as(:'b');
select public.stop_on_my_way();
select is(tests.rows(:'b'), 0, 'stopping deletes the position');
select is(public.location_state() #>> '{me,trip_until}', null, 'and ends the trip');

-- Places --------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select throws_ok($$select public.create_place('Home', 52.5, 13.4, 50)$$, 'P0001', 'FLOVE:INVALID:radius', 'not smaller than 100 m');
select throws_ok($$select public.create_place('  ', 52.5, 13.4)$$, 'P0001', 'FLOVE:INVALID:name', 'a place has a name');
select public.create_place('Work', 52.4, 13.3, 300, 'work') as work \gset
select public.create_place('P' || n, 52.4, 13.3) from generate_series(2, 5) n;
select throws_ok($$select public.create_place('Six', 52.4, 13.3)$$, 'P0001', 'FLOVE:LIMIT_REACHED:places', 'five are the most');
select is(jsonb_array_length(public.location_state() -> 'places'), 5, 'Ada sees hers');
select is(public.location_state() -> 'watch', '[]'::jsonb, 'and her phone watches nothing');
select throws_ok(format('select public.report_place_event(%L, ''arrive'')', :'work'), 'P0001', 'FLOVE:NOT_FOUND', 'they are not about her');

-- Ben, whom they are about, sees none of them
select tests.authenticate_as(:'b');
select is(public.location_state() -> 'places', '[]'::jsonb, 'Ben is not shown her places');
select is((select count(*)::int from public.places), 0, 'nor can he read them');
select is(jsonb_array_length(public.location_state() -> 'watch'), 5, 'his phone knows the circles');
select is((select x from jsonb_array_elements(public.location_state() -> 'watch') x where x ->> 'id' = :'work'), jsonb_build_object('id', :'work', 'lat', 52.4, 'lng', 13.3, 'radius_m', 300), 'without a name or a picture');
select throws_ok(format('select public.delete_place(%L)', :'work'), 'P0001', 'FLOVE:NOT_FOUND', 'he cannot delete one');
select throws_ok(format('select public.update_place(%L, ''Mine'', 1, 1, 200, ''pin'')', :'work'), 'P0001', 'FLOVE:NOT_FOUND', 'nor change it');
select lives_ok($$select public.create_place('Gym', 52.3, 13.2)$$, 'he has five of his own');
select tests.later();
select is(public.report_place_event(:'work', 'arrive', now() - interval '20 minutes'), true, 'he arrives');
select is(public.report_place_event(:'work', 'arrive', now() - interval '10 minutes'), false, 'only once');
select is((select count(*)::int from public.feed_events where type = 'place_arrive'), 0, 'his feed does not say so');
select is(public.location_state() #> '{me,at_place}', 'null'::jsonb, 'nor does his map');
select is(tests.last_push(:'b', 'place_arrive'), null, 'nor his phone');
select is(tests.last_push(:'a', 'place_arrive') #>> '{body_args,title}', 'Work', 'Ada reads where');
select is((select count(*)::int from public.feed_events where type like 'place_%' and (payload ? 'lat' or payload ? 'lng')), 0, 'without a position');
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.feed_events where type = 'place_arrive'), 1, 'and has a row');
select is(public.location_state() #>> '{partner,at_place,id}', :'work', 'Ben is at Work');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.feed_events where type = 'place_arrive'), 0, 'another couple reads nothing');
select tests.authenticate_as(:'b');
select is(public.report_place_event(:'work', 'leave', now() - interval '5 minutes'), true, 'he leaves');
select is(public.report_place_event(:'work', 'arrive', now() - interval '7 hours'), false, 'old news is dropped');
select tests.authenticate_as(:'a');
select is(public.location_state() #> '{partner,at_place}', 'null'::jsonb, 'and is nowhere again');
select lives_ok(format('select public.update_place(%L, ''Work'', 52.4, 13.3, 300, ''work'', false)', :'work'), 'Ada switches it off');
select tests.authenticate_as(:'b');
select is(jsonb_array_length(public.location_state() -> 'watch'), 4, 'his phone lets go of it');
select is(public.report_place_event(:'work', 'arrive'), false, 'and nothing is told');
select tests.config('false');
select throws_ok(format('select public.report_place_event(%L, ''arrive'')', :'work'), 'P0001', 'FLOVE:FORBIDDEN', 'places can be switched off for everyone');
select tests.config('true');
select public.set_location_consent(false);
select throws_ok(format('select public.report_place_event(%L, ''arrive'')', :'work'), 'P0001', 'FLOVE:FORBIDDEN', 'and need both of us');
select is(tests.loud_nos(:'a'), 0, 'stopping rings no phone');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.delete_place(%L)', :'work'), 'P0001', 'FLOVE:NOT_FOUND', 'another couple may not delete it');
select tests.authenticate_as(:'a');
select lives_ok(format('select public.delete_place(%L)', :'work'), 'Ada may');

-- Premium ends, the couple ends ----------------------------------------------------------------------------------------
select tests.authenticate_as(:'b');
select public.set_location_consent(true, 'live');
select public.report_location(52.6, 13.5, 12);
select tests.authenticate_as(:'a');
select public.report_location(52.5, 13.4, 12);
select tests.clear_auth();
select tests.premium(:'cpl', 'none');
select is(tests.rows(:'a') + tests.rows(:'b'), 0, 'without premium both positions are gone');
select tests.authenticate_as(:'a');
select is(public.report_location(52.5, 13.4, 12), false, 'and no new one comes');
select tests.clear_auth();
select tests.premium(:'cpl', 'test');
select tests.authenticate_as(:'a');
select public.report_location(52.5, 13.4, 12);
select public.unpair();
select tests.clear_auth();
select is((select count(*)::int from public.live_locations where couple_id = :'cpl')
        + (select count(*)::int from public.location_consent where couple_id = :'cpl')
        + (select count(*)::int from public.places where couple_id = :'cpl'), 0, 'an unpair leaves nothing');

-- Memories on the map
select tests.authenticate_as(:'c');
select public.create_memory('Kaş', date '2024-05-01', 'Kaş', null, 36.2, 29.6);
select is((public.list_memories() #>> '{0,lat}')::float8, 36.2::float8, 'a memory keeps where it was');
select tests.clear_auth();
select tests.premium(:'other', 'none');
select tests.authenticate_as(:'c');
select throws_ok($$select public.create_memory('Rome', date '2024-06-01', 'Rome', null, 41.9, 12.5)$$, 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'a new spot needs premium');
select lives_ok($$select public.create_memory('Rome', date '2024-06-01', 'Rome')$$, 'a memory does not');
select (x ->> 'id')::uuid as kas from jsonb_array_elements(public.list_memories()) x where x ->> 'title' = 'Kaş' \gset
select lives_ok(format('select public.update_memory(%L, ''Kaş again'', date ''2024-05-01'', ''Kaş'', 36.2, 29.6)', :'kas'), 'a spot from before stays');
select throws_ok(format('select public.update_memory(%L, ''Kaş'', date ''2024-05-01'', ''Kaş'', 36.3, 29.6)', :'kas'), 'P0001', 'FLOVE:PREMIUM_REQUIRED', 'moving it needs premium');
select lives_ok(format('select public.update_memory(%L, ''Kaş'', date ''2024-05-01'', ''Kaş'')', :'kas'), 'taking it off does not');

select * from finish();
rollback;

-- M20 on top of the M17 review: one export holds both, while paired and after an unpair
-- (20261231230000_settings_review_m17.sql, wrapped by 20261231240000_location.sql).
begin;
select plan(19);

select tests.create_user('x-a@example.test', 'Ada') as a \gset
select tests.create_user('x-b@example.test', 'Ben') as b \gset
select tests.make_couple(:'a', :'b', 'UTC') as cpl \gset
update public.couples set premium_source = 'test' where id = :'cpl';

insert into public.nudges (couple_id, from_user, day) values (:'cpl', :'a', '2026-01-05');
insert into public.game_prefs (user_id, comfort) values (:'a', 3) on conflict (user_id) do update set comfort = 3;
insert into public.game_rounds (id, couple_id, deck_id, type_key, mode, depth_cap, size)
  select '00000000-0000-4000-8000-0000000002c1', :'cpl', d.id, d.type_key, 'async', 1, 1 from public.game_decks d limit 1;
insert into public.game_growth (round_id, user_id, focus_area, wish) values
  ('00000000-0000-4000-8000-0000000002c1', :'a', 'time', 'ada wishes');

select tests.authenticate_as(:'b');
select public.set_location_consent(true, 'live');
select public.create_memory('Ben lake', date '2026-07-02', 'Lake', null, 47.5, 9.5);
select tests.authenticate_as(:'a');
select public.set_location_consent(true, 'live');
select public.report_location(52.5, 13.4, 12);
select public.create_place('Home', 52.5, 13.4);
select public.create_memory('Ada sea', date '2026-07-01', 'Sea', null, 36.2, 29.6);
select tests.authenticate_as(:'b');
select public.report_location(48.1, 11.5, 12);
select public.create_place('Secret spot', 48.2, 11.6) as secret \gset

-- while paired
select tests.authenticate_as(:'a');
select public.report_place_event(:'secret', 'arrive');
select public.export_my_data() as doc \gset
select is(:'doc'::jsonb ->> 'format', 'flove-export', 'the file of M17');
select is(:'doc'::jsonb #>> '{my_wishes,0,wish}', 'ada wishes', 'with my wish');
select is(jsonb_array_length(:'doc'::jsonb -> 'my_nudges'), 1, 'my nudge');
select ok((select bool_and(:'doc'::jsonb ? k) from unnest(array['my_reactions', 'earlier_couples', 'my_game_settings', 'memories']) k), 'and its other parts');
select is(:'doc'::jsonb -> 'earlier_couples', '[]'::jsonb, 'nothing earlier yet');
select is((:'doc'::jsonb #>> '{location,position,lat}')::float8, 52.5::float8, 'with my position');
select ok(:'doc' not like '%48.1%', 'not my partner''s');
select is(:'doc'::jsonb #>> '{places,0,name}', 'Home', 'my place');
select is(jsonb_array_length(:'doc'::jsonb -> 'places'), 1, 'and only mine');
select is(:'doc'::jsonb #>> '{my_place_events,0,kind}', 'arrive', 'when I arrived');
select ok(:'doc' not like '%Secret%', 'but not where: that is my partner''s place');
select is(jsonb_array_length(:'doc'::jsonb -> 'memory_places'), 2, 'and where our memories were');
select is(:'doc'::jsonb -> 'earlier_memory_places', '[]'::jsonb, 'none of an earlier couple');

-- after an unpair
select public.unpair();
select public.export_my_data() as doc \gset
select is(:'doc'::jsonb #>> '{earlier_couples,0,my_wishes,0,wish}', 'ada wishes', 'after an unpair my wish is among the earlier couples');
select is(:'doc'::jsonb #>> '{earlier_couples,0,memories,0,title}', 'Ada sea', 'like my memory');
select is(:'doc'::jsonb -> 'earlier_memory_places', '[{"title": "Ada sea", "day": "2026-07-01", "lat": 36.2, "lng": 29.6}]'::jsonb,
  'with where it was, and nothing of my former partner''s');
select is(:'doc'::jsonb -> 'memory_places', '[]'::jsonb, 'no shared ones are left');
select is(jsonb_build_array(:'doc'::jsonb -> 'location', :'doc'::jsonb -> 'places'), '[null, []]'::jsonb, 'position and places are gone');

reset role;
select ok(not has_function_privilege('anon', 'private.export_earlier_memory_places()', 'execute'), 'not for anonymous callers');
select * from finish();
rollback;

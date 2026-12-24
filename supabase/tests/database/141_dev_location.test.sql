-- M20: the Test partner bot and location (docs/plan/M04a-solo-testing.md).
begin;
select plan(14);
select tests.create_user('bot-loc@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select public.set_test_premium(true);
select ok(not public.dev_partner_status() -> 'pending' ? 'share_location', 'nothing waits for the bot at first');
select is(public.dev_partner_act('on_my_way', '{}') ->> 'result', 'nothing_pending', 'no trip before we both share');
select public.set_location_consent(true);
select ok(public.dev_partner_status() -> 'pending' ? 'share_location', 'my yes waits for its yes');
select public.dev_partner_do_everything();
select is(public.location_state() ->> 'active', 'true', '"Do everything" says yes');
select public.report_location(48.1, 11.5, 10);
select is(public.dev_partner_act('pause_location', '{}') ->> 'result', 'ok', 'it pauses');
select is(public.location_state() #>> '{partner,paused}', 'true', 'which I see');
select public.dev_partner_act('pause_location', '{}');
select is(public.location_state() ->> 'active', 'true', 'and goes on');
select public.dev_partner_act('on_my_way', '{}');
select isnt(public.location_state() #>> '{partner,trip_until}', null, 'it sets off');
select (public.location_state() #>> '{partner,position,lat}')::float8 as far \gset
select public.dev_partner_act('on_my_way', '{}');
select cmp_ok((public.location_state() #>> '{partner,position,lat}')::float8, '<', :'far'::float8, 'comes closer');
select public.dev_partner_act('on_my_way', '{}');
select public.dev_partner_act('on_my_way', '{}');
select public.dev_partner_act('on_my_way', '{}');
select is(public.location_state() #>> '{partner,trip_until}', null, 'and has arrived after five taps');
select is(public.dev_partner_act('place_event', '{}') ->> 'result', 'nothing_pending', 'no place yet');
select public.create_place('Home', 48.1, 11.5);
-- its pause was a while ago: one transaction has only one now()
select tests.clear_auth();
update public.location_consent set places_closed_at = places_closed_at - interval '1 hour';
select tests.authenticate_as(:'e');
select is(public.dev_partner_act('place_event', '{}') ->> 'result', 'ok', 'it arrives');
select is(public.location_state() #>> '{partner,at_place,since}' is not null, true, 'and is there');
select is(public.dev_partner_act('add_bucket', '{}') ->> 'result', 'ok', 'the older actions still work');
select * from finish();
rollback;

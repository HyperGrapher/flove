-- M16: the Test partner bot in Explore's extras (docs/plan/M04a-solo-testing.md).
begin;
select plan(11);
select tests.create_user('bot-extras@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is((select count(*)::int from jsonb_array_elements_text(public.dev_partner_status() -> 'pending') p where p in ('do_checkin', 'swipe_dates', 'fill_cup')), 0, 'nothing waits for the bot at first');
select public.start_or_get_checkin() as ch \gset
select public.answer_checkin((:'ch'::jsonb ->> 'id')::uuid, '{"connected": {"n": 3}, "heard": {"n": 3}, "fun": {"n": 3}}', true);
select id as idea from public.date_ideas where key = 'movie_in_sync' \gset
select public.vote_date_idea(:'idea', 'yes');
select public.save_cup_result('{"time_together": 4, "kind_words": 4, "touch_or_voice": 3, "little_surprises": 2, "help_with_things": 2, "support_for_goals": 4, "play_and_laughter": 3}');
select is((select count(*)::int from jsonb_array_elements_text(public.dev_partner_status() -> 'pending') p where p in ('do_checkin', 'swipe_dates', 'fill_cup')), 3, 'then all three do');
select public.dev_partner_do_everything();
select is((public.extras_state() #>> '{checkin,open}')::boolean, true, '"Do everything" opens the check-in');
select is(public.extras_state() #>> '{matches,0,key}', 'movie_in_sync', 'makes a match of my yes');
select is(public.extras_state() #>> '{cup,partner,top3,0}', 'little_surprises', 'and fills its cup');
select is(public.dev_partner_act('do_checkin', '{}') ->> 'result', 'nothing_pending', 'one check-in a week');
select is(public.dev_partner_act('swipe_dates', '{}') ->> 'result', 'nothing_pending', 'no idea twice');
select is(public.dev_partner_act('add_bucket', '{}') ->> 'result', 'ok', 'it adds to the bucket list');
select public.dev_partner_act('add_bucket', '{}');
select is((select count(distinct title)::int from public.bucket_items), 2, 'something else each time');
select is(public.dev_partner_act('play_round', '{}') ->> 'result', 'nothing_pending', 'the older actions still work');
select throws_ok($$select public.dev_partner_act('dance', '{}')$$, 'P0001', 'FLOVE:INVALID:action', 'unknown ones still fail');
select * from finish();
rollback;

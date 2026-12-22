-- M14: the Test partner bot plays and starts rounds (docs/plan/M04a-solo-testing.md).
begin;
select plan(9);
select tests.create_user('bot-games@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is(public.dev_partner_act('play_round', '{}') ->> 'result', 'nothing_pending', 'no round, nothing to play');
select public.start_round('little-things') as r \gset
select is(public.dev_partner_act('play_round', '{}') ->> 'count', '1', 'the bot plays my open round');
select is((select partner_finished from (select (public.get_round(:'r') ->> 'partner_finished_at') is not null as partner_finished) s), true, 'to the end');
select is(public.dev_partner_act('start_round', '{"deck": "sweet-and-silly"}') ->> 'result', 'ok', 'the bot starts a round');
select is((select (r ->> 'partner_finished_at') is not null and (r ->> 'my_done')::int = 0 from jsonb_array_elements(public.explore_state() -> 'open') r where r ->> 'deck' = 'sweet-and-silly'), true, 'and it is my turn');
select public.start_round('warm-up-to-real') as deep \gset
select public.dev_partner_act('play_round', jsonb_build_object('round_id', :'deep', 'cards', 1));
select is((public.get_round(:'deep') ->> 'partner_done')::int, 1, 'card by card when asked');
select public.start_round('tiny-debates') as pairs \gset
select public.dev_partner_do_everything();
select is((select count(*)::int from jsonb_array_elements(public.explore_state() -> 'open') r where r ->> 'partner_finished_at' is null), 0, '"Do everything" plays every open round');
select is((select count(*)::int from jsonb_array_elements(public.get_round(:'pairs') -> 'prompts') c where (c ->> 'partner_done')::boolean), 12, 'all twelve pairs');
select throws_ok($$select public.dev_partner_act('dance', '{}')$$, 'P0001', 'FLOVE:INVALID:action', 'unknown actions still fail');
select * from finish();
rollback;

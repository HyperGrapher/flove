-- M21E: the Test partner bot, "Guess the song" and "Who sent it?" (docs/plan/M04a-solo-testing.md).
begin;
select plan(9);
select tests.create_user('bot-clip@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select is(public.dev_partner_act('play_who', '{}') ->> 'result', 'nothing_pending', 'too few songs, which it says');
select public.dev_partner_act('send_clip', '{}');
select is(public.round_list() #>> '{rounds,0,kind}', 'clip', 'a clip to guess');
select is(public.round_list() #>> '{rounds,0,title}', null, 'without its title');
select gen_random_uuid() as r \gset
select public.send_clip(:'r', 'AAAAAAAAAAAAAAAAAAAAAA', 'Second Sunday', 0, 5000);
select public.dev_partner_act('guess_hum_right', '{}');
select is((select verdict from public.guess_rounds where id = :'r'), 'yes', 'the bot guesses my clip');
select public.share_song('spotify', 'BBBBBBBBBBBBBBBBBBBB' || lpad(n::text, 2, '0'), 'Song ' || n) from generate_series(1, 12) n;
select is(public.dev_partner_act('play_who', '{}') ->> 'result', 'ok', 'the bot starts a round and plays it');
select public.start_who_round() as w \gset
select is(jsonb_array_length(public.who_list() #> '{rounds,0,answered}'), 1, 'which waits for me');
select ok(not public.dev_partner_status() -> 'pending' ? 'play_who', 'not for the bot');
select public.answer_who_round(:'w', (select jsonb_object_agg(q #>> '{song,id}', jsonb_build_object('who', :'e', 'month', q -> 'months' -> 0))
  from jsonb_array_elements(public.who_list() #> '{rounds,0,questions}') q));
select is((select count(*)::int from jsonb_object_keys(public.who_list() #> '{rounds,0,answers}')), 2, 'both answers are there');
select public.start_who_round();
select ok(public.dev_partner_status() -> 'pending' ? 'play_who', 'a round I start waits for the bot');
select * from finish();
rollback;

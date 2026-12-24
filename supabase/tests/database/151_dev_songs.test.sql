-- M21A: the Test partner bot and songs (docs/plan/M04a-solo-testing.md).
begin;
select plan(9);
select tests.create_user('bot-song@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select ok(public.dev_partner_status() -> 'pending' ?& array['share_song', 'set_moment_song'], 'the bot has a song and a moment to send');
select ok(not public.dev_partner_status() -> 'pending' ? 'react_song', 'and nothing to react to');
select is(public.dev_partner_act('react_song', '{}') ->> 'result', 'nothing_pending', 'which it says');
select public.share_song('spotify', 'AAAAAAAAAAAAAAAAAAAAA1', 'Slow Ferry', null, null, true);
select ok(public.dev_partner_status() -> 'pending' ? 'react_song', 'my song waits for a reaction');
select public.dev_partner_do_everything();
select is(jsonb_array_length(public.today_songs() -> 'songs'), 2, '"Do everything": both picked');
select is((select reaction from public.song_reactions), 'fire', 'it reacted to mine');
select is(jsonb_array_length(public.moment_songs()), 1, 'and has a Song of the moment');
select is(public.moment_songs() #>> '{0,service}', 'spotify', 'from Spotify');
select public.dev_partner_act('set_moment_song', '{}');
select is(public.moment_songs() #>> '{0,service}', 'youtube', 'the next tap changes it');
select * from finish();
rollback;

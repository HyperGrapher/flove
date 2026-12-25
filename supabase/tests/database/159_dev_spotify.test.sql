-- M21F: the Test partner's pretended Spotify (docs/plan/M04a-solo-testing.md).
begin;
select plan(6);
select tests.create_user('bot-spotify@example.test', 'Eve') as e \gset
update public.profiles set is_tester = true where id = :'e';
create function tests.dev(p_user uuid, p_need text) returns jsonb language sql security definer as $$ select public.music_access(p_user, p_need) $$;
grant execute on all functions in schema tests to authenticated;
select tests.authenticate_as(:'e');
select public.dev_create_partner();
select public.dev_partner_act('spotify_play', '{}');
select is(tests.dev(:'e', 'now') #>> '{0,dev,now,title}', 'Never Gonna Give You Up', 'the bot plays a song');
select is(tests.dev(:'e', 'now') #>> '{0,token}', null, 'without any token');
select public.dev_partner_act('spotify_play', '{}');
select is(tests.dev(:'e', 'now') #> '{0,dev,now}', null, 'the next tap stops it');
select public.dev_partner_act('share_top_songs', '{}');
select is(public.my_music_account() ->> 'partner_shares_taste', 'true', 'it shares what it plays a lot');
select ok(not public.dev_partner_status() -> 'pending' ? 'spotify_play', '"Do everything" leaves it alone');
select is(public.dev_partner_act('share_song', '{}') ->> 'result', 'ok', 'the earlier actions still work');
select * from finish();
rollback;

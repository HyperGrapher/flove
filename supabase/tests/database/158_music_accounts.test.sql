-- M21F: the Spotify account (docs/design/14-music.md 7). The Edge Function's calls run as the owner here.
begin;
select plan(45);
select tests.create_user('account-a@example.test', 'Ada') as a \gset
select tests.create_user('account-b@example.test', 'Ben') as b \gset
select tests.create_user('account-c@example.test', 'Cem') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset
create function tests.token(p_user uuid) returns text language sql security definer as $$
  select private.music_token(m.secret_id) from private.music_accounts m where m.user_id = p_user $$;
create function tests.who(p_user uuid, p_need text) returns text language sql security definer as $$
  select coalesce(string_agg(x ->> 'token', ' '), '') from jsonb_array_elements(public.music_access(p_user, p_need)) x $$;
create function tests.plan_of(p_user uuid) returns jsonb language sql security definer as $$ select public.music_playlist_plan(p_user) $$;
create function tests.account(p_user uuid, p_token text, p_scopes text[]) returns void language sql security definer as $$
  select public.save_music_account(p_user, p_token, p_scopes) $$;
create function tests.playlist(p_user uuid, p_id text, p_add text[], p_remove text[]) returns void language sql security definer as $$
  select public.save_music_playlist(p_user, p_id, p_add, p_remove, true) $$;
create function tests.due() returns int language sql security definer as $$ select count(*)::int from private.playlists_due() $$;
create function tests.later(p_user uuid) returns void language sql security definer as $$
  update private.music_accounts set playlist_claimed_at = now() - interval '1 hour', playlist_synced_at = now() - interval '1 hour' where user_id = p_user $$;
create function tests.secrets() returns int language sql security definer as $$ select count(*)::int from vault.secrets $$;
grant execute on all functions in schema tests to anon, authenticated;
select tests.secrets() as before \gset

-- Nobody reads it
select tests.authenticate_as(:'a');
select throws_ok('select * from private.music_accounts', '42501', null, 'the table is closed');
select throws_ok(format('select public.music_access(%L, ''mine'')', :'a'), '42501', null, 'tokens are for the Edge Function');
select throws_ok(format('select public.save_music_account(%L, ''another-token'', ''{}'')', :'a'), '42501', null, 'and nobody writes one');
select throws_ok(format('select public.renew_music_token(%L, ''x'', null)', :'b'), '42501', null, 'or breaks one');
select throws_ok('select public.set_music_sharing(p_now => true)', 'FLOVE:NOT_FOUND', 'no switch without an account');
select is(public.my_music_account() ->> 'connected', 'false', 'not connected');
select tests.authenticate_anon();
select throws_ok('select public.my_music_account()', '42501', null, 'not for somebody signed out');

-- Connected: everything is off
select tests.account(:'a', 'token-of-ada', '{user-read-currently-playing}');
select tests.authenticate_as(:'a');
select is(public.my_music_account() - 'scopes', '{"connected": true, "works": true, "again": false, "show_now": false, "show_recent": false,
  "share_taste": false, "playlist": null, "partner_shows_now": false, "partner_shares_taste": false}'::jsonb, 'connected, and all is off');
select is(tests.token(:'a'), 'token-of-ada', 'the token is in Vault');
select is(tests.who(:'b', 'now'), '', 'my partner gets nothing');
select is(tests.who(:'a', 'mine'), 'token-of-ada', 'I may ask for my own song');
select throws_ok('select public.set_music_sharing(p_taste => true)', 'FLOVE:INVALID:scope', 'only what Spotify agreed to');

-- Listening now
select is(public.set_music_sharing(p_now => true) ->> 'show_now', 'true', 'on');
select is(tests.who(:'b', 'now'), 'token-of-ada', 'my partner sees it');
select is(tests.who(:'a', 'now'), '', 'I do not see theirs');
select is(tests.who(:'c', 'now'), '', 'a stranger sees nothing');
select tests.authenticate_as(:'b');
select is(public.my_music_account() ->> 'partner_shows_now', 'true', 'their phone knows it');
select tests.authenticate_as(:'a');
select public.set_music_sharing(p_now => false);
select is(tests.who(:'b', 'now'), '', 'off means off at once');
select public.set_music_sharing(p_now => true);

-- Recently played, and songs we both play
select tests.account(:'a', 'token-of-ada-2', '{user-read-currently-playing,user-read-recently-played,user-top-read,playlist-modify-private}');
select is(public.my_music_account() ->> 'show_now', 'true', 'signing in again keeps my choices');
select is(tests.who(:'a', 'recent'), '', 'recently played is off');
select public.set_music_sharing(p_recent => true, p_taste => true);
select is(tests.who(:'a', 'recent'), 'token-of-ada-2', 'on for me');
select is(tests.who(:'b', 'recent'), '', 'never for my partner');
select is(tests.who(:'a', 'common'), '', 'songs we both play need both');
select tests.account(:'b', 'token-of-ben', '{user-top-read}');
select tests.authenticate_as(:'b');
select public.set_music_sharing(p_taste => true);
select is(tests.who(:'b', 'common'), 'token-of-ben token-of-ada-2', 'with both, mine first');
reset role;
select public.save_music_common(:'a', '{"both": []}');
select is(public.music_common_kept(:'b'), '{"both": []}'::jsonb, 'kept for both');
update private.music_common set made_at = now() - interval '25 hours';
select is(public.music_common_kept(:'b'), null, 'for a day');
select public.save_music_common(:'a', '{"both": []}');
select tests.authenticate_as(:'b');
select public.set_music_sharing(p_taste => false);
select is((select count(*)::int from tests.who(:'a', 'common') x where x <> ''), 0, 'one of us stops');
reset role;
select is((select count(*)::int from private.music_common), 0, 'and the list is gone');

-- A new token, and a no
select is(public.renew_music_token(:'a', 'token-of-ada', 'late'), 'token-of-ada-2', 'who used an old token gets the current one');
select is(public.renew_music_token(:'a', 'token-of-ada', null), 'token-of-ada-2', 'and its "no" does not count');
select is(public.renew_music_token(:'a', 'token-of-ada-2', 'token-of-ada-3'), 'token-of-ada-3', 'a new one takes its place');
select is(tests.token(:'a'), 'token-of-ada-3', 'in Vault too');

-- The playlist
select tests.authenticate_as(:'a');
select public.share_song('spotify', 'AAAAAAAAAAAAAAAAAAAAAA', 'One') as one \gset
select public.share_song('youtube', 'videovideo1', 'Two');
select is(tests.plan_of(:'a'), null, 'no playlist, no plan');
select tests.playlist(:'a', 'playlist0000000000001', '{}', '{}');
select is(tests.plan_of(:'a') -> 'add', '["AAAAAAAAAAAAAAAAAAAAAA"]'::jsonb, 'a song without a match stays out');
select tests.playlist(:'a', 'playlist0000000000001', '{AAAAAAAAAAAAAAAAAAAAAA}', '{}');
select tests.later(:'a');
select is(tests.due(), 0, 'nothing to do');
reset role;
insert into public.music_tracks (service, external_id, title) values ('youtube', 'videovideo1', 'Two');
select public.save_music_match('videovideo1', 'BBBBBBBBBBBBBBBBBBBBBB', true);
select is(tests.due(), 1, 'a match moves the playlist');
select tests.authenticate_as(:'a');
select public.delete_song(:'one');
select is(tests.plan_of(:'a') - 'playlist_id', '{"add": ["BBBBBBBBBBBBBBBBBBBBBB"], "remove": ["AAAAAAAAAAAAAAAAAAAAAA"]}'::jsonb, 'one comes, one goes');
select is(tests.due(), 0, 'not twice within ten minutes');
select tests.playlist(:'a', 'playlist0000000000001', '{BBBBBBBBBBBBBBBBBBBBBB}', '{AAAAAAAAAAAAAAAAAAAAAA}');
select is(public.my_music_account() #> '{playlist,songs}', '1'::jsonb, 'the page counts');

-- After half a year, export and leaving
reset role;
update private.music_accounts set connected_at = now() - interval '171 days' where user_id = :'a';
select tests.authenticate_as(:'a');
select is(public.my_music_account() ->> 'again', 'true', 'it asks before the 180 days end');
select ok(public.export_my_data()::text ~ 'my_spotify_account' and public.export_my_data()::text !~ 'token-of', 'the export has the switches and no token');
select public.unpair();
select is(public.my_music_account() - 'scopes' - 'again', '{"connected": true, "works": true, "show_now": false, "show_recent": true,
  "share_taste": false, "playlist": null, "partner_shows_now": false, "partner_shares_taste": false}'::jsonb, 'unpairing ends what we shared');
reset role;
select public.renew_music_token(:'a', 'token-of-ada-3', null);
select is(public.music_access(:'a', 'recent'), '[]'::jsonb, 'a refused token is not tried again');
select tests.authenticate_as(:'a');
select public.disconnect_music();
select is(tests.secrets(), :before + 1, 'disconnecting deletes the token');
reset role;
delete from auth.users where id = :'b';
select is(tests.secrets(), :before::int, 'and so does deleting the account');
select * from finish();
rollback;

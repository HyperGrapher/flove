-- M21A: songs, reactions, Song of the moment, tracks, push and export (docs/design/14-music.md 4).
begin;
select plan(83);
select tests.create_user('song-a@example.test', 'Ada') as a \gset
select tests.create_user('song-b@example.test', 'Ben') as b \gset
select tests.create_user('song-c@example.test', 'Cem') as c \gset
select tests.make_couple(:'a', :'b') as cpl \gset
create function tests.pushes(p_user uuid) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind like 'song%' $$;
create function tests.events(p_type text) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where type = p_type $$;
create function tests.said(p_word text) returns int language sql security definer as $$
  select (select count(*) from public.feed_events e where e::text ilike '%' || p_word || '%')::int
    + (select count(*) from public.notification_outbox o where o::text ilike '%' || p_word || '%')::int $$;
create function tests.config(p_key text, p_value jsonb) returns void language sql security definer as $$
  insert into public.app_config (key, value) values (p_key, p_value) on conflict (key) do update set value = excluded.value $$;
create function tests.on(p_name text) returns boolean language sql security definer as $$ select private.music_on(p_name) $$;
create function tests.save(p_service text, p_id text, p_title text, p_artist text default null, p_cover text default null, p_ms int default null)
returns void language sql security definer as $$ select public.save_music_track(p_service, p_id, p_title, p_artist, p_cover, 300, 300, p_ms) $$;
create function tests.songs_at(p_ago interval) returns void language sql security definer as $$
  update public.songs set created_at = created_at - p_ago, day = day - 1 $$;
create function tests.count_moments(p_user uuid) returns int language sql security definer as $$
  select count(*)::int from public.moment_songs where user_id = p_user $$;
grant execute on all functions in schema tests to anon, authenticated;
\set sp 'AAAAAAAAAAAAAAAAAAAAA1'
\set sp2 'AAAAAAAAAAAAAAAAAAAAA2'
\set yt 'abc_DEF-123'

-- Sharing
select tests.save('spotify', :'sp', 'Slow Ferry', null, 'https://covers.example.test/1');
select tests.authenticate_as(:'a');
select throws_ok(format('select public.share_song(%L, %L)', 'spotify', :'sp2'), 'FLOVE:INVALID:title', 'a song nobody could look up needs a title');
select throws_ok(format('select public.share_song(%L, %L, %L)', 'spotify', :'sp2', '   '), 'FLOVE:INVALID:title', 'blanks are no title');
select throws_ok($$select public.share_song('spotify', 'short', 'x')$$, 'FLOVE:INVALID:link', 'a Spotify id has 22 letters and digits');
select throws_ok($$select public.share_song('spotify', 'AAAAAAAAAAAAAAAAAAA/../', 'x')$$, 'FLOVE:INVALID:link', 'and nothing else');
select throws_ok(format('select public.share_song(%L, %L, %L)', 'youtube', :'sp', 'x'), 'FLOVE:INVALID:link', 'a YouTube id has eleven');
select throws_ok($$select public.share_song('youtube', null, 'x')$$, 'FLOVE:INVALID:link', 'no id is no link');
select throws_ok(format('select public.share_song(%L, %L, %L)', 'hum', :'sp', 'x'), 'FLOVE:INVALID:service', 'no other service');
select throws_ok(format('select public.share_song(%L, %L, %L)', 'spotify', :'sp', repeat('x', 81)), 'FLOVE:INVALID:title', 'a title has 80 letters');
select throws_ok(format('select public.share_song(%L, %L, null, null, %L)', 'spotify', :'sp', repeat('x', 281)), 'FLOVE:INVALID:note', 'a line has 280');
select public.share_song('spotify', :'sp', null, null, ' For the ferry ', true) as s1 \gset
select is(public.today_songs() #>> '{songs,0,track,title}', 'Slow Ferry', 'today: the song with its track');
select is(public.today_songs() #>> '{songs,0,note}', 'For the ferry', 'and its line, trimmed');
select is((public.today_songs() ->> 'day')::date, public.couple_today(:'cpl'), 'of the couple day');
select ok((public.today_songs() ->> 'next_day_start')::timestamptz > now(), 'with the next day start');
select is(tests.pushes(:'b'), 1, 'one push for the partner');
select is(tests.pushes(:'a'), 0, 'none for me');
select throws_ok('select * from public.notification_outbox', '42501', null, 'the outbox is not readable');

-- A second pick on the same day
select public.share_song('youtube', :'yt', 'Paper Lanterns', 'Lale', null, true) as s2 \gset
select is(jsonb_array_length(public.today_songs() -> 'songs'), 1, 'one pick per person and day');
select is(public.today_songs() #>> '{songs,0,id}', :'s2', 'the newer one');
select is(jsonb_array_length(public.song_list()), 2, 'the earlier one stays in Our songs');
select is((select day from public.songs where id = :'s1'), null, 'without a day');
select is(tests.pushes(:'b'), 1, 'still one push a day');
select is(tests.events('song_shared'), 2, 'and two rows in the feed');
select public.share_song('spotify', :'sp', 'My name for it');
select is(jsonb_array_length(public.today_songs() -> 'songs'), 1, 'a song for Our songs is no pick');
select is(tests.said('Ferry') + tests.said('Lanterns') + tests.said('My name'), 0, 'no title in the feed or a push');
select is((select jsonb_agg(payload order by payload::text) from public.feed_events where type = 'song_shared'),
  '[{"today": false}, {"today": true}, {"today": true}]'::jsonb, 'the payload says only if it is the pick');

-- The partner
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.songs), 3, 'the partner reads the songs');
select is((select count(*)::int from public.music_tracks), 1, 'and the track');
select throws_ok($$insert into public.songs (couple_id, shared_by, service, external_id) select couple_id, shared_by, service, external_id from public.songs limit 1$$, '42501', null, 'nobody writes songs directly');
select throws_ok($$update public.music_tracks set title = 'x'$$, '42501', null, 'or tracks');
select throws_ok($$insert into public.music_tracks (service, external_id, title) values ('spotify', 'x', 'x')$$, '42501', null, 'not a new one either');
select throws_ok($$insert into public.song_reactions select id, shared_by, 'love' from public.songs limit 1$$, '42501', null, 'or reactions');
select throws_ok($$delete from public.moment_songs$$, '42501', null, 'or moments');
select throws_ok(format('select public.save_music_track(%L, %L, %L)', 'spotify', :'sp', 'x'), '42501', null, 'the lookup is the server''s');
select throws_ok($$select public.music_switches(array['x'])$$, '42501', null, 'and so are the switches');
select throws_ok(format('select public.edit_song(%L, %L)', :'s2', 'x'), 'FLOVE:FORBIDDEN', 'only the sharer names a song');
select throws_ok(format('select public.delete_song(%L)', :'s2'), 'FLOVE:FORBIDDEN', 'or removes it');

-- Reactions
select throws_ok(format('select public.react_song(%L, %L)', :'s2', 'meh'), 'FLOVE:INVALID:reaction', 'three reactions, no other');
select public.react_song(:'s2', 'fire');
select is(tests.events('song_reacted'), 1, 'the first reaction is a row in the feed');
select public.react_song(:'s2', 'love');
select is(tests.events('song_reacted'), 1, 'a change is not');
select is(public.today_songs() #>> '{songs,0,reactions,0,reaction}', 'love', 'but it counts');
select public.react_song(:'s2', null);
select is(jsonb_array_length(public.today_songs() #> '{songs,0,reactions}'), 0, 'null takes it back');
select public.react_song(:'s2', 'love');
select is(tests.events('song_reacted'), 1, 'and once more is no news');
select is(tests.pushes(:'a'), 0, 'a reaction never rings');
select tests.authenticate_as(:'a');
select throws_ok(format('select public.react_song(%L, %L)', :'s2', 'love'), 'FLOVE:FORBIDDEN', 'not on my own song');

-- Naming and removing
select throws_ok(format('select public.edit_song(%L)', :'s2'), 'FLOVE:INVALID:title', 'a song without a track keeps a title');
select public.edit_song(:'s2', 'Paper Lanterns', 'Lale and the Harbour');
select is((select own_artist from public.songs where id = :'s2'), 'Lale and the Harbour', 'the artist is added');
select public.edit_song(:'s1');
select is((select note from public.songs where id = :'s1'), null, 'a looked-up song may lose all own words');
select public.delete_song(:'s2');
select is((select count(*)::int from public.songs where id = :'s2'), 0, 'removed');
select is((select count(*)::int from public.song_reactions), 0, 'with its reactions');
select throws_ok(format('select public.delete_song(%L)', :'s2'), 'FLOVE:NOT_FOUND', 'once');

-- Song of the moment
select throws_ok(format('select public.set_moment_song(%L, %L)', 'spotify', :'sp2'), 'FLOVE:INVALID:title', 'the same checks');
select throws_ok(format('select public.set_moment_song(%L, %L, null, null, null, %L)', 'spotify', :'sp', 'radio'), 'FLOVE:INVALID:source', 'two sources');
select tests.events('song_shared') as shared \gset
select tests.pushes(:'b') as rang \gset
select public.set_moment_song('youtube', :'yt', 'Night Bus');
select public.set_moment_song('spotify', :'sp', null, null, 'Now', 'spotify_now', now() + interval '1 day');
select is(tests.count_moments(:'a'), 1, 'one row per person, the last one');
select is(public.moment_songs() #>> '{0,track,title}', 'Slow Ferry', 'with its track');
select ok((public.moment_songs() #>> '{0,set_at}')::timestamptz <= now(), 'never set in the future');
select is(tests.pushes(:'b')::text, :'rang', 'a moment never rings');
select is(tests.events('song_shared')::text, :'shared', 'and is no row in the feed');
select is((select bool_and(silent) from public.feed_events where type = 'songs_changed'), true, 'only a silent refresh');
select public.set_moment_song('youtube', :'yt', 'Night Bus', null, null, 'picked', now() - interval '2 hours');
select is((public.moment_songs() #>> '{0,set_at}')::timestamptz, now() - interval '2 hours', 'Undo brings back the old time');
select tests.authenticate_as(:'b');
select is(jsonb_array_length(public.moment_songs()), 1, 'the partner sees it');
select is(public.moment_songs() #>> '{0,kept}', 'false', 'not kept yet');
select public.keep_moment_song(:'a') as kept \gset
select is((select shared_by from public.songs where id = :'kept'), :'a'::uuid, 'kept under the name of who set it');
select is(public.keep_moment_song(:'a')::text, :'kept', 'once and only once');
select is(public.moment_songs() #>> '{0,kept}', 'true', 'and the heart is on');
select is(tests.pushes(:'a') + tests.pushes(:'b'), 1, 'without a push');
select throws_ok(format('select public.keep_moment_song(%L)', :'b'), 'FLOVE:NOT_FOUND', 'nothing to keep from me');
select public.clear_moment_song();
select is(tests.count_moments(:'a'), 1, 'I take off only mine');
select tests.authenticate_as(:'a');
select public.clear_moment_song();
select is(tests.count_moments(:'a'), 0, 'taken off');

-- The next day, and the daily limit
select tests.songs_at(interval '1 day');
select is(jsonb_array_length(public.today_songs() -> 'songs'), 0, 'yesterday''s pick leaves Home');
select lives_ok(format('do $d$ begin for i in 1..50 loop perform public.share_song(%L, %L); end loop; end $d$', 'spotify', :'sp'), 'fifty songs a day');
select throws_ok(format('select public.share_song(%L, %L)', 'spotify', :'sp'), 'FLOVE:LIMIT_REACHED:songs', 'and no more');
select throws_ok(format('do $d$ begin for i in 1..101 loop perform public.set_moment_song(%L, %L); end loop; end $d$', 'spotify', :'sp'),
  'FLOVE:LIMIT_REACHED:moment_songs', 'a hundred changes of the moment');
select is(jsonb_array_length(public.song_list(null, 10)), 10, 'the list comes in pages');

-- Export
select is(jsonb_array_length(public.export_my_data() -> 'my_songs'), 53, 'the export has my songs');
select ok(public.export_my_data() -> 'my_songs' @> jsonb_build_array(jsonb_build_object('link', 'https://open.spotify.com/track/' || :'sp')), 'with their links');

-- Somebody else, and a former partner
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.songs) + (select count(*)::int from public.music_tracks) + (select count(*)::int from public.moment_songs), 0, 'a stranger sees nothing');
select throws_ok('select public.today_songs()', 'FLOVE:NOT_PAIRED', 'and needs a partner');
select tests.authenticate_as(:'b');
select public.unpair();
select is((select count(*)::int from public.songs) + (select count(*)::int from public.music_tracks) + (select count(*)::int from public.song_reactions), 0, 'a former partner sees nothing either');
select throws_ok(format('select public.react_song(%L, %L)', :'s1', 'love'), 'FLOVE:NOT_PAIRED', 'and can''t react');
select tests.authenticate_as(:'a');
select is(jsonb_array_length(public.export_my_data() #> '{earlier_couples,0,my_songs}'), 53, 'the export knows the songs of an earlier couple');

-- Switches and a second lookup
select tests.clear_auth();
select is(tests.on('spotify_search'), true, 'on without a row');
select tests.config('music_spotify_search', 'false');
select is(tests.on('spotify_search'), false, 'off with one');
select tests.save('spotify', :'sp', 'Slow Ferry', 'Mira Sol', null, 221000);
select tests.save('spotify', :'sp', 'Slow Ferry (new)');
select is((select t.title || '|' || t.artist || '|' || t.cover_url || '|' || t.duration_ms from public.music_tracks t where t.external_id = :'sp'),
  'Slow Ferry (new)|Mira Sol|https://covers.example.test/1|221000', 'a lookup that knows less takes nothing away');
select * from finish();
rollback;

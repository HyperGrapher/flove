-- M21C: songs on memories, in letters, "Our song", the Spotify version and the search count (docs/design/14-music.md 5.4, 5.5).
begin;
select plan(63);
select tests.create_user('moment-a@example.test', 'Ada') as a \gset
select tests.create_user('moment-b@example.test', 'Ben') as b \gset
select tests.create_user('moment-c@example.test', 'Cem') as c \gset
select tests.create_user('moment-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
create function tests.save(p_service text, p_id text, p_title text) returns void language sql security definer as $$
  select public.save_music_track(p_service, p_id, p_title) $$;
create function tests.events_for(p_couple uuid, p_like text) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where couple_id = p_couple and type like p_like $$;
create function tests.pushes_of(p_user uuid, p_kind text) returns int language sql security definer as $$
  select count(*)::int from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.all_songs(p_couple uuid) returns int language sql security definer as $$
  select count(*)::int from public.songs where couple_id = p_couple $$;
create function tests.video() returns jsonb language sql as $$
  select jsonb_path_query_first(public.song_list(), '$[*] ? (@.service == "youtube").track') $$;
create function tests.make_due() returns void language sql security definer as $$
  update public.letters set open_at = now() - interval '1 minute' where trigger_kind = 'date' and status = 'sealed' $$;
create function tests.deliver() returns int language sql security definer as $$ select private.deliver_due_letters() $$;
create function tests.take() returns jsonb language sql security definer as $$ select public.take_music_search('youtube') $$;
create function tests.used(p_day_ago int, p_count int) returns void language sql security definer as $$
  delete from private.music_usage;
  insert into private.music_usage values ('youtube', (now() at time zone 'America/Los_Angeles')::date - p_day_ago, p_count) $$;
create function tests.match(p_yt text, p_sp text, p_sure boolean) returns void language sql security definer as $$
  select public.save_music_match(p_yt, p_sp, p_sure) $$;
create function tests.search(p_query text, p_results jsonb) returns jsonb language plpgsql security definer as $$
begin perform public.save_music_search('spotify', p_query, p_results); return public.music_search_cached('spotify', p_query); end $$;
create function tests.search_later(p_query text) returns jsonb language plpgsql security definer as $$
begin update private.music_searches set until = now() - interval '1 second'; return public.music_search_cached('spotify', p_query); end $$;
grant execute on all functions in schema tests to anon, authenticated;
\set sp 'BBBBBBBBBBBBBBBBBBBBB1'
\set sp2 'BBBBBBBBBBBBBBBBBBBBB2'
\set sp3 'BBBBBBBBBBBBBBBBBBBBB3'
\set yt 'xyz_DEF-123'
select tests.save('spotify', :'sp', 'Slow Ferry');
select tests.save('spotify', :'sp2', 'Three Tides');
select tests.save('youtube', :'yt', 'Paper Lanterns');
select jsonb_build_object('service', 'spotify', 'external_id', :'sp') as ferry \gset
select jsonb_build_object('service', 'spotify', 'external_id', :'sp2') as tides \gset
select jsonb_build_object('service', 'youtube', 'external_id', :'yt') as lanterns \gset

-- Memories
select tests.authenticate_as(:'a');
select public.create_memory(p_title => 'Kas', p_song => :'ferry') as m1 \gset
select is((public.list_memories() #>> '{0,song_id}')::uuid, (select id from public.songs), 'a new song on a memory is in Our songs');
select is(tests.pushes_of(:'b', 'song_shared'), 0, 'without a push of its own');
select is(tests.events_for(:'cpl', 'song_shared'), 0, 'and without a feed row');
select public.create_memory(p_title => 'Ferry again', p_song => :'ferry') as m2 \gset
select is(tests.all_songs(:'cpl'), 1, 'the same track twice is one song');
select public.update_memory(:'m1', 'Kas 2026', current_date - 30, null);
select isnt((select song_id from public.memories where id = :'m1'), null, 'an older app that says nothing about songs keeps it');
select public.update_memory(:'m1', 'Kas 2026', current_date - 30, null, p_song => '{}');
select is((select song_id from public.memories where id = :'m1'), null, 'an empty one takes it off');
select id as s1 from public.songs \gset
select public.update_memory(:'m1', 'Kas 2026', current_date - 30, null, p_song => jsonb_build_object('id', :'s1'));
select is((select song_id from public.memories where id = :'m1'), :'s1'::uuid, 'a song of Our songs');
select throws_ok(format('select public.create_memory(p_title => %L, p_song => %L)', 'x', '{"service":"spotify","external_id":"short"}'), 'FLOVE:INVALID:link', 'a wrong id is refused');
select throws_ok(format('select public.create_memory(p_title => %L, p_song => %L)', 'x', jsonb_build_object('service', 'spotify', 'external_id', :'sp3')), 'FLOVE:INVALID:title', 'a song nobody knows needs a title');
select tests.authenticate_as(:'b');
select is((public.list_memories() #>> '{0,song_id}') is not null, true, 'the partner sees it on the memory');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.create_memory(p_title => %L, p_song => %L)', 'x', jsonb_build_object('id', :'s1')), 'FLOVE:NOT_FOUND', 'another couple''s song is refused');
select is((select count(*)::int from public.memories), 0, 'and no memory is left behind');

-- A closed letter
select tests.authenticate_as(:'a');
select public.create_letter_draft('cant_sleep', 'For the night', 'Listen', null, :'tides') as l1 \gset
select id as closed from public.songs where letter_id = :'l1' \gset
select is((select song_id from public.letter_bodies where letter_id = :'l1'), :'closed'::uuid, 'the song is in the sealed part');
select is(jsonb_array_length(public.song_list()), 2, 'its sender has it');
select public.edit_song(:'closed', 'For you', null, null);
select public.seal_letter(:'l1');
select tests.events_for(:'cpl', 'songs_changed') as silent \gset
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.songs), 1, 'closed: not in the table');
select is(jsonb_array_length(public.song_list()), 1, 'not in the list');
select is(position('Three Tides' in public.song_list()::text), 0, 'not by name');
select is((select count(*)::int from public.music_tracks where external_id = :'sp2'), 0, 'not as a track');
select is((select count(*)::int from public.letter_bodies), 0, 'not in the letter');
select is((select count(*)::int from public.feed_events where subject_id = :'closed'), 0, 'not in the feed, also after a change');
select throws_ok(format('select public.react_song(%L, %L)', :'closed', 'love'), 'FLOVE:NOT_FOUND', 'not by a reaction');
select throws_ok(format('select public.edit_song(%L, %L)', :'closed', 'x'), 'FLOVE:NOT_FOUND', 'not by a change');
select throws_ok(format('select public.delete_song(%L)', :'closed'), 'FLOVE:NOT_FOUND', 'not by a deletion');
select throws_ok(format('select public.set_our_song(%L)', :'closed'), 'FLOVE:NOT_FOUND', 'not as our song');
select throws_ok(format('select public.create_memory(p_title => %L, p_song => %L)', 'x', jsonb_build_object('id', :'closed')), 'FLOVE:NOT_FOUND', 'not on a memory');
select is(position('letter' in public.song_list()::text) > 0, true, 'the field is there');
select is(public.song_list() #>> '{0,letter_id}', null, 'and says nothing');
-- the sender's own Song of the moment gives nothing away either
select tests.authenticate_as(:'a');
select public.set_moment_song('spotify', :'sp2');
select tests.authenticate_as(:'b');
select is(public.moment_songs() #>> '{0,kept}', 'false', 'the heart does not tell that the song is in a letter');
select is(public.keep_moment_song(:'a') <> :'closed'::uuid, true, 'and the heart does not hand it out');
select public.set_mood('cant_sleep');
select is((select status from public.letters where id = :'l1'), 'delivered', 'the feeling delivers it');
select is((select letter_id from public.songs where id = :'closed'), null, 'and the song is open');
select is((select created_at from public.songs where id = :'closed'), now(), 'shared now, so on top of Our songs');
select is((select song_id from public.letter_bodies where letter_id = :'l1'), :'closed'::uuid, 'the letter names it');

-- By date, by a draft that is deleted, by a changed mind
select tests.authenticate_as(:'a');
select public.create_letter_draft('date', 'Later', 'Listen', now() + interval '1 day', :'lanterns') as l2 \gset
select public.update_letter_draft(:'l2', 'Later', 'Listen!', now() + interval '1 day');
select isnt((select song_id from public.letter_bodies where letter_id = :'l2'), null, 'an older app keeps the song');
select public.seal_letter(:'l2');
select tests.authenticate_as(:'b');
select is((select count(*)::int from public.songs where service = 'youtube'), 0, 'a date letter hides its song too');
select tests.make_due();
select tests.deliver();
select is((select count(*)::int from public.songs where service = 'youtube'), 1, 'until its time comes');
select tests.authenticate_as(:'a');
select tests.all_songs(:'cpl') as before \gset
select public.create_letter_draft('miss_me', 'Draft', 'Listen', null, jsonb_build_object('service', 'spotify', 'external_id', :'sp3', 'title', 'Mine')) as l3 \gset
select is(tests.all_songs(:'cpl'), :before + 1, 'a draft has its own song');
select public.update_letter_draft(:'l3', 'Draft', 'Listen', p_song => jsonb_build_object('id', :'s1'));
select is(tests.all_songs(:'cpl'), :before, 'another song: the first one is gone');
select is((select letter_id from public.songs where id = :'s1'), null, 'a song of Our songs stays open');
select public.update_letter_draft(:'l3', 'Draft', 'Listen', p_song => '{}');
select is((select song_id from public.letter_bodies where letter_id = :'l3'), null, 'taken off');
select is(tests.all_songs(:'cpl'), :before, 'and Our songs keep theirs');
select public.update_letter_draft(:'l3', 'Draft', 'Listen', p_song => jsonb_build_object('service', 'spotify', 'external_id', :'sp3', 'title', 'Mine'));
select public.delete_letter_draft(:'l3');
select is(tests.all_songs(:'cpl'), :before, 'a deleted draft takes its song along');

-- Our song
select public.set_our_song(:'s1');
select is((select our_song_id from public.couples where id = :'cpl'), :'s1'::uuid, 'our song');
select is(tests.pushes_of(:'b', 'our_song_set'), 1, 'the partner hears of it');
select public.set_our_song(:'s1');
select is(tests.events_for(:'cpl', 'our_song_set'), 1, 'the same one again is no news');
select tests.authenticate_as(:'b');
select public.set_our_song(:'closed');
select is((select our_song_id from public.couples where id = :'cpl'), :'closed'::uuid, 'the partner may choose too');
select public.set_our_song(null);
select is((select our_song_id from public.couples where id = :'cpl'), null, 'and take it off');
select is(tests.events_for(:'cpl', 'our_song_set'), 2, 'without a word');
select public.set_our_song(:'closed');
select tests.authenticate_as(:'a');
select public.delete_song(:'closed');
select is((select our_song_id from public.couples where id = :'cpl'), null, 'a removed song is nobody''s song');
select is((select song_id from public.letter_bodies where letter_id = :'l1'), null, 'and in no letter');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.set_our_song(%L)', :'s1'), 'FLOVE:NOT_FOUND', 'not another couple''s');

-- The Spotify version
select tests.authenticate_as(:'a');
select tests.match(:'yt', :'sp', false);
select is(tests.video() #>> '{spotify,title}', 'Slow Ferry', 'a video names its song at Spotify');
select is(tests.video() #>> '{spotify,sure}', 'false', 'and whether that is sure');
select tests.match(:'yt', null, null);
select is(tests.video() #> '{spotify}', 'null'::jsonb, 'or that there is none');
select isnt(tests.video() #>> '{matched_at}', null, 'and when that was asked');

-- The count and the cache
select is(tests.take() ->> 'ok', 'true', 'the first search of the day');
select tests.used(0, 99);
select is((tests.take() ->> 'ok') || (tests.take() ->> 'ok'), 'truefalse', 'the hundredth is the last');
select ok((tests.take() ->> 'back_at')::timestamptz between now() and now() + interval '25 hours', 'with the time of the next one');
select tests.used(1, 100);
select is(tests.take() ->> 'ok', 'true', 'the next day in California starts again');
select is(tests.search('ferry', '[1]'), '[1]'::jsonb, 'an answer is kept');
select is(tests.search_later('ferry'), null, 'for a day');
select throws_ok($$select public.take_music_search('youtube')$$, '42501', null, 'only the server counts');
select throws_ok($$select public.save_music_match('xyz_DEF-123', null, null)$$, '42501', null, 'and matches');

select * from finish();
rollback;

-- M21E: Guess the song and Who sent it? (docs/design/14-music.md 6.2, 6.3).
begin;
select plan(75);
select tests.create_user('clip-a@example.test', 'Ada') as a \gset
select tests.create_user('clip-b@example.test', 'Ben') as b \gset
select tests.create_user('clip-c@example.test', 'Cem') as c \gset
select tests.create_user('clip-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
create function tests.pushes(p_user uuid, p_kind text) returns text language sql security definer as $$
  select string_agg(title_key || ' ' || body_key || ' ' || open_link || ' ' || body_args::text, ',' order by created_at)
  from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.streak_kinds(p_user uuid) returns text[] language sql security definer as $$
  select kinds from public.couple_activity where user_id = p_user $$;
create function tests.matches(p_title text, p_guess text) returns boolean language sql security definer as $$
  select private.title_matches(p_title, p_guess) $$;
create function tests.round(p_id uuid) returns jsonb language sql as $$
  select jsonb_path_query_first(public.round_list(), '$.rounds[*] ? (@.id == $id)', jsonb_build_object('id', p_id)) $$;
create function tests.back(p_song uuid, p_at timestamptz) returns void language sql security definer as $$
  update public.songs set created_at = p_at where id = p_song $$;
create function tests.track(p_id text, p_title text) returns void language sql security definer as $$
  insert into public.music_tracks (service, external_id, title, artist) values ('spotify', p_id, p_title, 'Northlight') $$;
create function tests.plays(p_id uuid) returns int language sql security definer as $$ select plays from public.guess_rounds where id = p_id $$;
create function tests.answers(p_round uuid, p_who uuid) returns jsonb language sql security definer as $$
  select jsonb_object_agg(e.key, jsonb_build_object('who', p_who, 'month', e.value ->> 0)) from public.who_rounds r, jsonb_each(r.months) e where r.id = p_round $$;
create function tests.drawn() returns uuid[] language sql security definer as $$ select array_agg(distinct x) from public.who_rounds r, unnest(r.song_ids) x $$;
create function tests.closed_drawn() returns text language sql security definer as $$
  select count(*) || ' closed, ' || count(*) filter (where s.id = any(tests.drawn())) || ' drawn' from public.songs s where s.letter_id is not null $$;
grant execute on all functions in schema tests to anon, authenticated;

-- Titles as Spotify writes them
select ok(tests.matches('Second Sunday - Remastered 2011', 'second sunday'), 'a remaster is the same song');
select ok(tests.matches('Paper Lanterns (feat. Kaya Lind)', 'Paper lanterns'), 'a guest is not part of the title');
select ok(tests.matches('(I Can''t Get No) Rain', 'rain'), 'also in front');
select ok(tests.matches('Second Sunday - Live', 'Second Sunday Live'), 'the whole title counts as well');
select ok(not tests.matches('Second Sunday', 'Sunday'), 'half a title does not count by itself');
select ok(tests.matches('(Untitled)', 'untitled'), 'a title that is only an extra stays');
select ok(not tests.matches('Second Sunday', null), 'no guess is no match');

-- Sending
\set r1 '22222222-0000-4000-8000-000000000001'
\set t1 'AAAAAAAAAAAAAAAAAAAAA1'
select tests.track(:'t1', 'Second Sunday - Remastered 2011');
select tests.authenticate_as(:'a');
select throws_ok(format($$select public.send_clip(%L, 'nope', 'x', 0, 5000)$$, :'r1'), 'FLOVE:INVALID:link', 'an id has its shape');
select throws_ok(format($$select public.send_clip(%L, %L, ' ', 0, 5000)$$, :'r1', :'t1'), 'FLOVE:INVALID:title', 'a title is needed');
select throws_ok(format($$select public.send_clip(%L, %L, 'x', -1, 5000)$$, :'r1', :'t1'), 'FLOVE:INVALID:start', 'not before the song');
select throws_ok(format($$select public.send_clip(%L, %L, 'x', 0, 7000)$$, :'r1', :'t1'), 'FLOVE:INVALID:length', '5, 10 or 20 seconds');
select public.send_clip(:'r1', :'t1', 'Second Sunday - Remastered 2011', 72000, 10000, 'Northlight', 'we danced to it in socks');
select lives_ok(format($$select public.send_clip(%L, %L, 'x', 0, 5000)$$, :'r1', :'t1'), 'the same id again');
select is(jsonb_array_length(public.round_list() -> 'rounds'), 1, 'is the same round');
select is(public.round_list() #>> '{week,used}', '0', 'a clip is no hum of the week');
select is(tests.round(:'r1') #>> '{card,spotify_id}', :'t1', 'the sender sees the song');
select is(public.round_list() ->> 'partner_can_play', 'false', 'the partner''s Spotify is not connected');
select is(tests.streak_kinds(:'a'), array['game'], 'a clip counts for the streak');
select throws_ok(format('select public.more_seconds(%L)', :'r1'), 'FLOVE:FORBIDDEN', 'the sender needs no more seconds');

-- The secret
select tests.authenticate_as(:'b');
select throws_ok(format($$select public.send_clip(%L, %L, 'x', 0, 5000)$$, :'r1', :'t1'), 'FLOVE:NOT_FOUND', 'nobody takes a round over');
select is(tests.pushes(:'b', 'round_sent'), 'notif_round_sent_clip_title notif_round_sent_clip_body flove://open/guess/' || :'r1' || ' {"name": "Ada"}', 'the push says who, not what');
select ok(public.round_list()::text !~* 'sunday|northlight|socks|AAAAAA', 'nothing in the list names it');
select ok((select string_agg(r::text, '') from public.guess_rounds r) !~* 'sunday|northlight|socks|AAAAAA', 'nor in the table');
select is((select count(*)::int from public.guess_secrets), 0, 'the secret is not readable');
select is((select count(*)::int from public.music_tracks), 0, 'nor the track');
select is(public.play_clip(:'r1'), jsonb_build_object('spotify_id', :'t1', 'start_ms', 72000, 'clip_ms', 10000), 'a play has what Spotify needs and no more');
select is(tests.plays(:'r1'), 1, 'and is counted');
select is(public.more_seconds(:'r1'), 1, '5 more seconds');
select is(public.more_seconds(:'r1'), 2, 'and again');
select throws_ok(format('select public.more_seconds(%L)', :'r1'), 'FLOVE:LIMIT_REACHED:seconds', 'not a third time');
select is(public.play_clip(:'r1') ->> 'clip_ms', '20000', 'the clip is longer now');
select throws_ok(format('select public.save_round(%L)', :'r1'), 'FLOVE:CONFLICT', 'keeping it does not show it early');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.play_clip(%L)', :'r1'), 'FLOVE:NOT_FOUND', 'a stranger plays nothing');
select throws_ok(format('select public.more_seconds(%L)', :'r1'), 'FLOVE:NOT_FOUND', 'and gets no seconds');

-- The guess
select tests.authenticate_as(:'b');
select public.guess_round(:'r1', 'sunday morning?') as g \gset
select is(:'g'::jsonb #>> '{card,spotify_id}', :'t1', 'the answer has the song');
select is(:'g'::jsonb #>> '{card,artist}', 'Northlight', 'with its artist');
select is(:'g'::jsonb ->> 'extra_used', '2', 'and the seconds it took');
select throws_ok(format('select public.more_seconds(%L)', :'r1'), 'FLOVE:CONFLICT', 'no seconds after the guess');
select lives_ok(format('select public.play_clip(%L)', :'r1'), 'but it still plays');
select is(tests.plays(:'r1'), 2, 'uncounted');
select matches(tests.pushes(:'a', 'round_guessed'), '^notif_round_guessed_clip_title notif_round_guessed_clip_body', 'the sender is asked');
select is(tests.round(:'r1') ->> 'saved', 'false', 'not in Our songs yet');
select public.save_round(:'r1') as s1 \gset
select is(public.song_list() #>> '{0,service}', 'spotify', 'kept as the real song');
select is(public.song_list() #>> '{0,shared_by}', :'a', 'under the name of who picked it');
select tests.authenticate_as(:'a');
select is(public.save_round(:'r1'), :'s1'::uuid, 'kept once');
select is(tests.round(:'r1') ->> 'saved', 'true', 'the round knows it');
select public.judge_round(:'r1', 'close');
select gen_random_uuid() as r2 \gset
select public.send_clip(:'r2', :'t1', 'Second Sunday - Remastered 2011', 0, 5000);
select tests.authenticate_as(:'b');
select is(tests.round(:'r2') ->> 'saved', 'false', 'before the guess the list does not say that we have it');
select is(public.guess_round(:'r2', 'The second sunday') ->> 'verdict', 'yes', 'right without the extras');
select is(public.save_round(:'r2'), :'s1'::uuid, 'a song we have already is not doubled');

-- Who sent it?
select throws_ok('select public.start_who_round()', 'FLOVE:NOT_ENOUGH:songs', 'twelve songs are needed');
select is(public.who_list() ->> 'songs', '1', 'the page can say how many there are');
select tests.authenticate_as(:'a');
select tests.back(public.share_song('spotify', 'BBBBBBBBBBBBBBBBBBBB' || lpad(n::text, 2, '0'), 'Song ' || n, null, case when n = 1 then 'our balcony in June' end),
  now() - make_interval(months => n % 4)) from generate_series(1, 6) n;
select tests.authenticate_as(:'b');
select tests.back(public.share_song('spotify', 'CCCCCCCCCCCCCCCCCCCC' || lpad(n::text, 2, '0'), 'Tune ' || n), now() - make_interval(months => n % 3)) from generate_series(1, 4) n;
select public.seal_letter(public.create_letter_draft('cant_sleep', 'x', 'y', null, '{"service": "spotify", "external_id": "DDDDDDDDDDDDDDDDDDDDDD", "title": "Closed"}'));
select throws_ok('select public.start_who_round()', 'FLOVE:NOT_ENOUGH:songs', 'the song of a closed letter does not count');
select public.share_song('spotify', 'CCCCCCCCCCCCCCCCCCCC99', 'Tune 99') as last \gset
select tests.authenticate_as(:'a');
select public.start_who_round() as w1 \gset
select is(public.start_who_round(), :'w1'::uuid, 'a second tap is the same round');
select is(public.who_list() ->> 'songs', '12', 'twelve');
select is(jsonb_array_length(public.who_list() #> '{rounds,0,questions}'), 5, 'five songs');
select ok((select bool_and(jsonb_array_length(q -> 'months') = 3 and (q -> 'months') ? (q ->> 'month'))
  from jsonb_array_elements(public.who_list() #> '{rounds,0,questions}') q), 'three months each, one of them right');
select is(tests.pushes(:'b', 'who_started'), 'notif_who_started_title notif_who_started_body flove://open/who/' || :'w1' || ' {"name": "Ada"}', 'the partner is asked to play');
select throws_ok(format('select public.answer_who_round(%L, %L)', :'w1', '{}'), 'FLOVE:INVALID:answers', 'an answer says something');
select throws_ok(format('select public.answer_who_round(%L, %L)', :'w1', jsonb_build_object(gen_random_uuid(), '{}'::jsonb)), 'FLOVE:INVALID:answers', 'only about the five');
select throws_ok(format('select public.answer_who_round(%L, %L)', :'w1', tests.answers(:'w1', :'c')), 'FLOVE:INVALID:answers', 'and about the two of us');
select public.answer_who_round(:'w1', tests.answers(:'w1', :'a')) as mine \gset
select is(tests.pushes(:'b', 'who_answered'), null, 'nothing to see for the partner yet');
select throws_ok(format('select public.answer_who_round(%L, %L)', :'w1', tests.answers(:'w1', :'a')), 'FLOVE:CONFLICT', 'one answer each');
select tests.authenticate_as(:'b');
select is(public.who_list() #> '{rounds,0,questions}', :'mine'::jsonb -> 'questions', 'both have the same five');
select is(public.who_list() #>> '{rounds,0,answered,0}', :'a', 'I see that my partner has played');
select is(public.who_list() #> '{rounds,0,answers}', '{}'::jsonb, 'but not what');
select is((select count(*)::int from public.who_answers), 0, 'also not in the table');
select public.answer_who_round(:'w1', tests.answers(:'w1', :'b')) as theirs \gset
select ok(:'theirs'::jsonb -> 'answers' ? :'a' and :'theirs'::jsonb -> 'answers' ? :'b', 'now both answers are there');
select is((select count(*)::int from public.who_answers), 2, 'in the table too');
select matches(tests.pushes(:'a', 'who_answered'), '^notif_who_answered_title', 'and the first to play hears it');
select tests.authenticate_as(:'c');
select is((select count(*)::int from public.who_rounds) + (select count(*)::int from public.who_answers), 0, 'a stranger sees no round');
select throws_ok(format('select public.answer_who_round(%L, %L)', :'w1', '{}'), 'FLOVE:NOT_FOUND', 'and answers none');

-- Not too many at once; a deleted song; a closed letter is never drawn
select tests.authenticate_as(:'a');
do $$ begin for n in 1..3 loop perform public.answer_who_round(x.id, tests.answers(x.id, auth.uid())) from (select public.start_who_round() as id) x; end loop; end $$;
select throws_ok('select public.start_who_round()', 'FLOVE:LIMIT_REACHED:who', 'three may wait for the partner');
select is(tests.closed_drawn(), '1 closed, 0 drawn', 'a closed letter''s song is not in any round');
select ok(public.export_my_data()::text ~ 'my_song_clips' and public.export_my_data()::text ~ 'my_who_sent_it', 'the export knows both games');
select tests.authenticate_as(:'b');
select public.delete_song(s.id) from public.songs s where s.shared_by = :'b' and s.letter_id is null;
select ok((select bool_and(q #>> '{shared_by}' = :'a') from jsonb_path_query(public.who_list(), '$.rounds[*].questions[*]') q), 'deleted songs are left out');
select tests.authenticate_as(:'a');
select public.unpair();
select is((select count(*)::int from public.who_rounds), 0, 'after an unpair no round is left to see');
select * from finish();
rollback;

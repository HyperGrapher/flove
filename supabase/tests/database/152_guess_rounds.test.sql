-- M21D: Hum it (docs/design/14-music.md 6.1, 6.3, 6.4).
begin;
select plan(94);
select tests.create_user('hum-a@example.test', 'Ada') as a \gset
select tests.create_user('hum-b@example.test', 'Ben') as b \gset
select tests.create_user('hum-c@example.test', 'Cem') as c \gset
select tests.create_user('hum-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
create function tests.pushes(p_user uuid, p_kind text) returns text language sql security definer as $$
  select string_agg(title_key || ' ' || body_key || ' ' || open_link || ' ' || body_args::text, ',' order by created_at)
  from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.payloads() returns text language sql security definer as $$
  select string_agg(type || payload::text, ' ') from public.feed_events where type like 'round%' $$;
create function tests.streak_kinds(p_user uuid) returns text[] language sql security definer as $$
  select kinds from public.couple_activity where user_id = p_user $$;
create function tests.key(p_title text) returns text language sql security definer as $$ select private.title_key(p_title) $$;
create function tests.meta(p_path text, p_meta jsonb) returns void language sql security definer as $$
  update storage.objects set metadata = p_meta where name = p_path $$;
create function tests.age(p_round uuid, p_ago interval) returns void language sql security definer as $$
  update public.guess_rounds set created_at = now() - p_ago, guessed_at = now() - p_ago, judged_at = now() - p_ago where id = p_round $$;
create function tests.clean() returns void language sql security definer as $$ select private.hum_cleanup() $$;
create function tests.week_ago() returns void language sql security definer as $$ update private.hum_weeks set monday = monday - 7 $$;
create function tests.orphans() returns text[] language sql security definer as $$
  select coalesce(array_agg(path order by path), '{}') from public.purge_orphans() where bucket = 'couple-audio' $$;
create function tests.files(p_user uuid) returns int language sql security definer as $$
  select count(*)::int from public.account_files(p_user) where bucket = 'couple-audio' $$;
create function tests.premium(p_couple uuid, p_source text) returns void language sql security definer as $$
  update public.couples set premium_source = p_source where id = p_couple $$;
create function tests.put(p_path text) returns void language plpgsql as $$
begin
  insert into storage.objects (bucket_id, name, owner_id) values ('couple-audio', p_path, auth.uid()::text);
  perform tests.meta(p_path, '{"mimetype": "audio/mp4", "size": 80000}');
end $$;
-- a hum from start to sent, as whoever is signed in
create function tests.hum(p_title text, p_hint text default null) returns uuid language plpgsql as $$
declare v_id uuid := gen_random_uuid();
begin
  perform tests.put(public.create_round(v_id, p_title, 'Northlight', p_hint, 8000, array[10, 50, 90]::smallint[]));
  perform public.send_round(v_id);
  return v_id;
end $$;
create function tests.round(p_id uuid) returns jsonb language sql as $$
  select jsonb_path_query_first(public.round_list(), '$.rounds[*] ? (@.id == $id)', jsonb_build_object('id', p_id)) $$;
grant execute on all functions in schema tests to anon, authenticated;

-- Titles
select is(tests.key('The Second Sunday!'), tests.key('second sunday'), 'an article, capitals and punctuation do not matter');
select is(tests.key('Für Elise'), tests.key('fur elise'), 'accents do not matter');
select is(tests.key('Die Straße'), tests.key('strasse'), 'a German article and ß');
select is(tests.key('Don’t Stop'), tests.key('dont stop'), 'an apostrophe');
select isnt(tests.key('Second Sunday'), tests.key('sunday morning'), 'another title is another title');
select is(tests.key('The'), 'the', 'a title that is only an article stays');
select isnt(tests.key('Калинка'), tests.key('Катюша'), 'other alphabets keep their letters');
select isnt(tests.key('???'), tests.key('!!!'), 'only signs: compared as they are');

-- Draft and upload
select tests.authenticate_as(:'a');
\set r1 '11111111-0000-4000-8000-000000000001'
select throws_ok(format($$select public.create_round(%L, '  ', null, null, 8000, '{1}')$$, :'r1'), 'FLOVE:INVALID:title', 'a title is needed');
select throws_ok(format($$select public.create_round(%L, 'x', null, null, 400, '{1}')$$, :'r1'), 'FLOVE:INVALID:duration', 'too short');
select throws_ok(format($$select public.create_round(%L, 'x', null, null, 11000, '{1}')$$, :'r1'), 'FLOVE:INVALID:duration', 'too long');
select throws_ok(format($$select public.create_round(%L, 'x', null, null, 8000, '{101}')$$, :'r1'), 'FLOVE:INVALID:peaks', 'peaks end at 100');
select throws_ok(format($$select public.create_round(%L, 'x', null, null, 8000, '{1}', 'clip')$$, :'r1'), 'FLOVE:INVALID:kind', 'only hums so far');
select public.create_round(:'r1', 'Second Sunday', 'Northlight', 'we danced to it in socks', 8000, '{10,50,90}') as p1 \gset
select is(:'p1', :'cpl' || '/hums/' || :'r1' || '.m4a', 'the path of the recording');
select is(public.create_round(:'r1', 'Second Sunday', null, null, 8000, '{1}'), :'p1', 'the same id again goes on with the draft');
select throws_ok(format('select public.send_round(%L)', :'r1'), 'FLOVE:INVALID:recording', 'nothing to send without a recording');
select throws_ok(format($$insert into storage.objects (bucket_id, name) values ('couple-audio', %L)$$, :'cpl' || '/hums/' || gen_random_uuid() || '.m4a'),
  '42501', null, 'no file without a draft');
select tests.authenticate_as(:'b');
select throws_ok(format($$insert into storage.objects (bucket_id, name) values ('couple-audio', %L)$$, :'p1'), '42501', null, 'nobody uploads for the hummer');
select throws_ok(format($$select public.create_round(%L, 'x', null, null, 8000, '{1}')$$, :'r1'), 'FLOVE:NOT_FOUND', 'nor takes the draft over');
select tests.authenticate_as(:'a');
select lives_ok(format('select tests.put(%L)', :'p1'), 'the hummer uploads');
select tests.meta(:'p1', '{"mimetype": "image/png", "size": 80000}');
select throws_ok(format('select public.send_round(%L)', :'r1'), 'FLOVE:INVALID:recording', 'a wrong type is refused');
select tests.meta(:'p1', '{"mimetype": "audio/mp4", "size": 2000000}');
select throws_ok(format('select public.send_round(%L)', :'r1'), 'FLOVE:INVALID:recording', 'a wrong size too');
select tests.meta(:'p1', '{"mimetype": "audio/mp4", "size": 80000}');
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where bucket_id = 'couple-audio'), 0, 'the partner hears nothing before it is sent');
select is((select count(*)::int from public.guess_rounds), 0, 'and sees no draft');
select is(jsonb_array_length(public.round_list() -> 'rounds'), 0, 'also not in the list');
select throws_ok(format('select public.guess_round(%L, %L)', :'r1', 'x'), 'FLOVE:NOT_FOUND', 'nor can they guess it');

-- Sent: the secret
select tests.authenticate_as(:'a');
select public.send_round(:'r1');
select lives_ok(format('select public.send_round(%L)', :'r1'), 'sending twice is sending once');
select is(public.round_list() #>> '{week,used}', '1', 'one hum this week');
select is(public.round_list() #>> '{week,limit}', '3', 'of three');
select is(tests.streak_kinds(:'a'), array['game'], 'a hum counts for the streak');
select is(tests.round(:'r1') ->> 'title', 'Second Sunday', 'the hummer sees the own title');
select throws_ok(format('select public.guess_round(%L, %L)', :'r1', 'x'), 'FLOVE:FORBIDDEN', 'the hummer cannot guess');
select throws_ok(format('select public.save_round(%L)', :'r1'), 'FLOVE:CONFLICT', 'nor put the title into Our songs before the guess');
select tests.authenticate_as(:'b');
select is(tests.pushes(:'b', 'round_sent'), 'notif_round_sent_hum_title notif_round_sent_hum_body flove://open/guess/' || :'r1' || ' {"name": "Ada"}', 'the push says who, not what');
select is((select count(*)::int from storage.objects where name = :'p1'), 1, 'the partner can listen now');
select is((select count(*)::int from public.guess_secrets), 0, 'the secret is not readable');
select ok(tests.round(:'r1') ->> 'title' is null and tests.round(:'r1') ->> 'artist' is null and tests.round(:'r1') ->> 'hint' is null, 'nor in the list');
select is(tests.round(:'r1') ->> 'has_hint', 'true', 'there is a hint');
select ok(public.round_list()::text !~* 'sunday|northlight|socks', 'no word of it anywhere in the list');
select ok((select string_agg(e::text, '') from public.feed_events e) !~* 'sunday|northlight|socks', 'nor in the feed');
select throws_ok(format('select public.judge_round(%L, %L)', :'r1', 'yes'), 'FLOVE:FORBIDDEN', 'the guesser does not judge');
select throws_ok(format('select public.save_round(%L)', :'r1'), 'FLOVE:CONFLICT', 'keeping it does not show the title early');
select throws_ok(format('select public.delete_round(%L)', :'r1'), 'FLOVE:FORBIDDEN', 'only the hummer takes it back');
set local storage.allow_delete_query = 'true';
with x as (delete from storage.objects where name = :'p1' returning 1) select is((select count(*)::int from x), 0, 'the partner cannot delete the file');
select is(public.open_hint(:'r1'), 'we danced to it in socks', 'the hint');
select isnt(tests.round(:'r1') ->> 'hint_opened_at', null, 'it is noted that it was used');
select is(tests.round(:'r1') ->> 'hint', 'we danced to it in socks', 'and stays open');
select tests.authenticate_as(:'c');
select throws_ok(format('select public.open_hint(%L)', :'r1'), 'FLOVE:NOT_FOUND', 'a stranger finds no round');
select is((select count(*)::int from storage.objects where bucket_id = 'couple-audio'), 0, 'and no recording');
select is((select count(*)::int from public.guess_rounds) + (select count(*)::int from public.guess_secrets), 0, 'and no row');

-- One guess, then the hummer says
select tests.authenticate_as(:'b');
select throws_ok(format('select public.guess_round(%L, %L)', :'r1', '   '), 'FLOVE:INVALID:guess', 'an empty guess is no guess');
select is(public.guess_round(:'r1', 'sunday morning?') ->> 'title', 'Second Sunday', 'the answer has the title');
select is(tests.round(:'r1') ->> 'status', 'guessed', 'it waits for the hummer');
select throws_ok(format('select public.guess_round(%L, %L)', :'r1', 'Second Sunday'), 'FLOVE:CONFLICT', 'one guess');
select is((select title from public.guess_secrets), 'Second Sunday', 'now the secret is readable');
select is(tests.streak_kinds(:'b'), array['game'], 'a guess counts for the streak');
select tests.authenticate_as(:'a');
select is(tests.pushes(:'a', 'round_guessed'), 'notif_round_guessed_hum_title notif_round_guessed_hum_body flove://open/guess/' || :'r1' || ' {"name": "Ben"}', 'the hummer is asked');
select throws_ok(format('select public.judge_round(%L, %L)', :'r1', 'wrong'), 'FLOVE:INVALID:verdict', 'three words, none of them "wrong"');
select public.judge_round(:'r1', 'close');
select throws_ok(format('select public.judge_round(%L, %L)', :'r1', 'yes'), 'FLOVE:CONFLICT', 'said is said');
select is(tests.pushes(:'b', 'round_judged'), 'notif_round_judged_title notif_round_judged_close_body flove://open/guess/' || :'r1' || ' {"name": "Ada"}', 'and the guesser hears it');

-- Right at once, and no idea
select tests.hum('The Second Sunday!') as r2 \gset
select tests.hum('Paper Lanterns') as r3 \gset
select tests.authenticate_as(:'b');
select is(public.guess_round(:'r2', 'second sunday') ->> 'verdict', 'yes', 'the exact title counts at once');
select is(tests.round(:'r2') ->> 'status', 'done', 'without a question');
select is(public.open_hint(:'r3'), null, 'no hint, no answer');
select is(public.guess_round(:'r3') ->> 'title', 'Paper Lanterns', '"I have no idea" shows it too');
select is(tests.round(:'r3') ->> 'gave_up', 'true', 'and says so');
select tests.authenticate_as(:'a');
select throws_ok(format('select public.judge_round(%L, %L)', :'r3', 'no'), 'FLOVE:CONFLICT', 'nothing to judge then');
select matches(tests.pushes(:'a', 'round_guessed'), 'notif_round_guessed_yes_body', 'the push says that it was right');
select ok(tests.payloads() !~* 'sunday|lantern|morning', 'no payload holds a title or a guess');

-- The week
select throws_ok($$select tests.hum('One too many')$$, 'FLOVE:LIMIT_REACHED:hums', 'three hums a week');
select tests.premium(:'cpl', 'test');
select is(public.round_list() #>> '{week,limit}', null, 'no limit with Flove Premium');
select lives_ok($$select tests.hum('Four')$$, 'the fourth goes');
select tests.premium(:'cpl', 'none');
select tests.week_ago();
select is(public.round_list() #>> '{week,used}', '0', 'a new Monday starts at zero');
select is((public.round_list() #>> '{week,next_monday}')::date, date_trunc('week', public.couple_today(:'cpl'))::date + 7, 'of the couple''s calendar');
select lives_ok($$select tests.hum('Five')$$, 'and there are hums again');

-- Kept in Our songs, taken back
select tests.authenticate_as(:'b');
select public.save_round(:'r1') as s1 \gset
select tests.authenticate_as(:'a');
select is(public.save_round(:'r1'), :'s1'::uuid, 'kept by both is one song');
select is(public.song_list() #>> '{0,service}', 'hum', 'in Our songs');
select is(public.song_list() #>> '{0,hum,path}', :'p1', 'with its sound');
select is(public.song_list() #>> '{0,shared_by}', :'a', 'under the hummer''s name');
select is(tests.round(:'r1') ->> 'saved', 'true', 'the round knows it');
select throws_ok(format($$select public.share_song('hum', %L, 'x')$$, :'r1'), 'FLOVE:INVALID:service', 'a hum is no song to share');

-- Clean-up
select tests.age(:'r1', '31 days'), tests.age(:'r2', '31 days'), tests.age(:'r3', '29 days');
select tests.clean();
select is((select count(*)::int from public.guess_rounds where audio_deleted_at is not null), 1, 'only what is old and not kept');
select is(tests.round(:'r2') ->> 'path', null, 'its sound is gone');
select is(tests.orphans(), array[:'cpl' || '/hums/' || :'r2' || '.m4a'], 'and its file is on tonight''s list');

select is(public.delete_round(:'r1'), :'p1', 'the hummer takes it back');
select ok(public.song_list() #>> '{0,own_title}' = 'Second Sunday' and public.song_list() #> '{0,hum}' = 'null', 'the kept song stays as a title');
select ok(:'p1' = any(tests.orphans()), 'the file goes tonight, if the app did not delete it');
select is((select count(*)::int from storage.objects where name = :'p1'), 1, 'the hummer still sees it, so the app can');
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where name = :'p1'), 0, 'the partner does not, from now on');

-- Export and account
select ok(public.export_my_data()::text !~ 'couple-audio', 'the export never holds the partner''s voice');
select ok(public.export_my_data()::text ~ 'sunday morning\?|second sunday', 'but my guesses');
select tests.authenticate_as(:'a');
select ok(public.export_my_data()::text ~ 'couple-audio', 'my own hums are in my export');
select is(tests.files(:'a') > 3, true, 'and go with my account');

-- After an unpair
select public.unpair();
select tests.authenticate_as(:'b');
select is((select count(*)::int from storage.objects where bucket_id = 'couple-audio'), 0, 'a former partner opens nothing');
select tests.authenticate_as(:'a');
select is((select count(*)::int from public.guess_rounds), 0, 'and no round is left to see');
select * from finish();
rollback;

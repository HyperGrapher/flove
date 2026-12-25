-- M21G: Listen together (docs/design/14-music.md 8).
begin;
select plan(64);
select tests.create_user('listen-a@example.test', 'Ada') as a \gset
select tests.create_user('listen-b@example.test', 'Ben') as b \gset
select tests.create_user('listen-c@example.test', 'Cem') as c \gset
select tests.create_user('listen-d@example.test', 'Dee') as d \gset
select tests.make_couple(:'a', :'b') as cpl \gset
select tests.make_couple(:'c', :'d') as other \gset
create function tests.pushes(p_user uuid, p_kind text) returns text language sql security definer as $$
  select string_agg(title_key || ' ' || open_link || ' ' || body_args::text, ',' order by created_at)
  from public.notification_outbox where user_id = p_user and kind = p_kind $$;
create function tests.events(p_type text, p_silent boolean) returns int language sql security definer as $$
  select count(*)::int from public.feed_events where type = p_type and silent = p_silent $$;
create function tests.track(p_service text, p_id text, p_title text, p_spotify text default null, p_sure boolean default false) returns void
language sql security definer as $$
  insert into public.music_tracks (service, external_id, title, artist, duration_ms, spotify_id, spotify_sure)
  values (p_service, p_id, p_title, 'Northlight', 221000, p_spotify, case when p_spotify is not null then p_sure end) $$;
create function tests.later(p_session interval, p_seen interval default '0') returns void language sql security definer as $$
  update public.listen_sessions set created_at = created_at - p_session, joined_at = joined_at - p_session, changed_at = changed_at - p_session;
  update private.listen_people set seen_at = seen_at - p_seen $$;
create function tests.unseen(p_user uuid, p_for interval) returns void language sql security definer as $$
  update private.listen_people set seen_at = now() - p_for where user_id = p_user $$;
create function tests.told(p_ago interval) returns void language sql security definer as $$
  update public.feed_events set created_at = created_at - p_ago where type = 'listen_invite' $$;
grant execute on all functions in schema tests to anon, authenticated;
select repeat('a', 22) as s1 \gset
select repeat('b', 22) as s2 \gset
select repeat('c', 22) as s3 \gset
select repeat('d', 22) as s4 \gset
select tests.track('spotify', :'s1', 'Slow Ferry');
select tests.track('youtube', 'lanterns_01', 'Paper Lanterns', :'s2', true);
select tests.track('youtube', 'unsure__001', 'Maybe', :'s3', false);

-- Inviting ---------------------------------------------------------------------------------------------------------------
select tests.authenticate_as(:'a');
select is(public.my_listen_session(), null, 'nothing yet');
select throws_ok($$select public.join_listen()$$, 'FLOVE:EXPIRED', 'nobody invited me');
select throws_ok($$select public.invite_listen('youtube', 'unsure__001')$$, 'FLOVE:INVALID:song', 'Spotify has to know the song for sure');
select throws_ok($$select public.invite_listen('spotify', 'short')$$, 'FLOVE:INVALID:link', 'a made up id');
select throws_ok($$select public.invite_listen('spotify', repeat('a', 22), p_position_ms => -1)$$, 'FLOVE:INVALID:position', 'no place before the beginning');
select public.set_music_ability(true);
select public.invite_listen('spotify', :'s1') as j \gset
select is((:'j')::jsonb ->> 'state', 'invited', 'an invitation');
select is((:'j')::jsonb #>> '{song,title}', 'Slow Ferry', 'with its song');
select is((:'j')::jsonb #>> '{song,duration_ms}', '221000', 'and its length');
select is((:'j')::jsonb -> 'here', jsonb_build_array(:'a'), 'my page is open');
select throws_ok($$select public.join_listen()$$, 'FLOVE:CONFLICT', 'not my own invitation');
select throws_ok($$select public.set_listen_state('play')$$, 'FLOVE:CONFLICT', 'nothing plays before the yes');
select throws_ok($$select public.queue_listen('spotify', repeat('d', 22))$$, 'FLOVE:CONFLICT', 'and there is no list');
reset role;
select is(tests.pushes(:'b', 'listen_invite'), 'notif_listen_invite_title flove://open/listen {"name": "Ada"}', 'one push, without the song');
select is((select payload from public.feed_events where type = 'listen_invite'), '{}'::jsonb, 'nor does the feed name it');

-- a second try within 15 minutes is quiet
select tests.authenticate_as(:'a');
select is(public.leave_listen() ->> 'state', 'over', 'taken back');
select public.invite_listen('spotify', :'s1');
select is(tests.events('listen_invite', false) || ' loud, ' || tests.events('listen_changed', true) || ' quiet', '1 loud, 2 quiet', 'one push per 15 minutes');

-- a stranger
select tests.authenticate_as(:'c');
select is(public.my_listen_session(), null, 'another couple sees nothing');
select is((select count(*)::int from public.listen_sessions) + (select count(*)::int from public.listen_queue), 0, 'nor in the tables');
select throws_ok($$insert into public.listen_queue (couple_id, added_by, service, external_id) values (gen_random_uuid(), auth.uid(), 'spotify', 'x')$$,
  '42501', null, 'nobody writes past the functions');

-- it ends after 15 minutes
select tests.later('16 minutes');
select tests.authenticate_as(:'b');
select is(public.my_listen_session() ->> 'state', 'over', 'the invitation is over');
select throws_ok($$select public.join_listen()$$, 'FLOVE:EXPIRED', 'too late');

-- Joining ------------------------------------------------------------------------------------------------------------------
select tests.told('20 minutes');
select tests.authenticate_as(:'a');
select public.invite_listen('spotify', :'s1', p_position_ms => 30000);
select tests.authenticate_as(:'b');
select is(public.my_listen_session(true) -> 'here', jsonb_build_array(:'a'), 'looking at an invitation is not a yes');
select is(public.join_listen() ->> 'state', 'waiting', 'both said yes; the phones load');
reset role;
select is(tests.pushes(:'a', 'listen_joined'), null, 'no push for somebody who is there');
select is(tests.events('listen_changed', true), 3, 'their Flove hears it quietly');
select tests.authenticate_as(:'b');
select public.set_music_ability(true);
select is(public.set_listen_state('ready', p_seq => 1) ->> 'state', 'waiting', 'ready for an older state does not count');
select is(public.set_listen_state('ready', p_seq => 2) ->> 'state', 'waiting', 'one phone is ready');
select throws_ok($$select public.set_listen_state('pause')$$, 'FLOVE:CONFLICT', 'nothing to pause yet');
select tests.authenticate_as(:'a');
select public.set_listen_state('ready', p_seq => 2) as j \gset
select is((:'j')::jsonb ->> 'state', 'on', 'both are ready: it begins');
select is((:'j')::jsonb ->> 'position_ms', '30000', 'where the invitation said');
select ok(((:'j')::jsonb ->> 'changed_at')::timestamptz > ((:'j')::jsonb ->> 'now')::timestamptz, 'a moment ahead, for both at once');
select is((:'j')::jsonb ->> 'played', '1', 'the first song');

-- Steering -----------------------------------------------------------------------------------------------------------------
select is(public.set_listen_state('pause', 42000) ->> 'position_ms', '42000', 'a pause where I heard it');
select tests.authenticate_as(:'b');
select public.set_listen_state('play') as j \gset
select is((:'j')::jsonb ->> 'position_ms' || ' ' || ((:'j')::jsonb ->> 'playing'), '42000 true', 'my partner goes on from there');
select tests.later('10 seconds');
select ok((public.set_listen_state('pause') ->> 'position_ms')::int between 52000 and 53000, 'the place moves on with the time');
select is(public.set_listen_state('seek', 90000) ->> 'playing', 'false', 'a jump keeps the pause');
select throws_ok($$select public.set_listen_state('dance')$$, 'FLOVE:INVALID:action', 'only what it knows');

select public.queue_listen('youtube', 'lanterns_01') as j \gset
select is((:'j')::jsonb #>> '{queue,0,spotify_id}', :'s2', 'a YouTube song with its Spotify version');
select is((:'j')::jsonb #>> '{queue,0,added_by}', :'b', 'and who added it');
select public.queue_listen('spotify', :'s4', 'Second Sunday', 'Northlight');
select tests.authenticate_as(:'a');
select (public.my_listen_session() ->> 'seq')::int as seq \gset
select is(public.set_listen_state('next', p_seq => :seq) #>> '{song,title}', 'Paper Lanterns', 'the next one');
select tests.authenticate_as(:'b');
select public.set_listen_state('next', p_seq => :seq) as j \gset
select is((:'j')::jsonb #>> '{song,title}', 'Paper Lanterns', 'both pressed Next at once: one song further, not two');
select is((:'j')::jsonb ->> 'played', '2', 'counted once');
select is(jsonb_array_length((:'j')::jsonb -> 'queue'), 1, 'the third song waits');
select is(public.invite_listen('spotify', :'s1') #>> '{song,title}', 'Slow Ferry', 'a song chosen meanwhile plays now');
select is(jsonb_array_length(public.drop_listen(((:'j')::jsonb #>> '{queue,0,id}')::uuid) -> 'queue'), 0, 'taken off the list');
select (public.my_listen_session() ->> 'seq')::int as seq \gset
select public.set_listen_state('next', p_seq => :seq) as j \gset
select is((:'j')::jsonb #>> '{song,title}' || ' ' || ((:'j')::jsonb ->> 'playing') || ' ' || ((:'j')::jsonb ->> 'position_ms'),
  'Slow Ferry false 0', 'after the last song it is quiet');

-- Fill up: only what Spotify has and what was not on
select public.share_song('spotify', :'s1');
select public.share_song('spotify', :'s4', p_title => 'Second Sunday');
select public.share_song('youtube', 'unsure__001');
select is((select string_agg(q ->> 'title', ',') from jsonb_array_elements(public.fill_listen() -> 'queue') q), 'Second Sunday', 'fills up from Our songs');

-- The end ------------------------------------------------------------------------------------------------------------------
select tests.unseen(:'a', '20 seconds');
select public.my_listen_session(true);
select is(public.my_listen_session(true) ->> 'state', 'on', '20 seconds offline change nothing');
select tests.unseen(:'a', '95 seconds');
select public.my_listen_session(true) as j \gset
select is((:'j')::jsonb ->> 'state' || ' ' || ((:'j')::jsonb ->> 'ended_by'), 'over ' || :'a', 'a phone that stays silent has left');
select throws_ok($$select public.set_listen_state('play')$$, 'FLOVE:EXPIRED', 'nothing to steer any more');
select is(public.keep_listened(), 1, 'keeps what is not in Our songs yet');
select is(public.keep_listened(), 0, 'once');
reset role;
select is((select shared_by from public.songs where external_id = 'lanterns_01'), :'b'::uuid, 'for who put it on');

-- Who invited has closed the page: a push, and a start without them
select tests.told('20 minutes');
select tests.authenticate_as(:'a');
select public.invite_listen('spotify', :'s1');
select tests.unseen(:'a', '5 minutes');
select tests.authenticate_as(:'b');
select is(public.invite_listen('spotify', :'s4') ->> 'state', 'waiting', 'inviting back is a yes');
select is(public.my_listen_session(true) #>> '{song,title}', 'Slow Ferry', 'to the song that was offered');
reset role;
select is(tests.pushes(:'a', 'listen_joined'), 'notif_listen_joined_title flove://open/listen {"name": "Ben"}', 'a push for somebody who is not there');
select tests.authenticate_as(:'b');
select is(public.set_listen_state('start') ->> 'state', 'on', 'without waiting');
select tests.authenticate_as(:'a');
select is(jsonb_array_length(public.my_listen_session(true) -> 'here'), 2, 'my partner comes in while it plays');
select is(public.leave_listen() ->> 'ended_by', :'a', 'and leaves');

-- The channel and a former partner --------------------------------------------------------------------------------------------
reset role;
insert into realtime.messages (topic, extension, event, private) values ('listen:' || :'cpl', 'broadcast', 'again', true);
select tests.authenticate_as(:'b');
select set_config('realtime.topic', 'listen:' || :'cpl', true);
select is((select count(*)::int from realtime.messages where topic = 'listen:' || :'cpl'), 1, 'we read our channel');
select lives_ok($$insert into realtime.messages (topic, extension, event, private) values (current_setting('realtime.topic'), 'broadcast', 'heart', true)$$, 'and write to it');
select tests.authenticate_as(:'c');
select is((select count(*)::int from realtime.messages where topic = 'listen:' || :'cpl'), 0, 'a stranger reads nothing');
select throws_ok($$insert into realtime.messages (topic, extension, event, private) values (current_setting('realtime.topic'), 'broadcast', 'heart', true)$$, '42501', null, 'and writes nothing');
select tests.authenticate_as(:'b');
select public.unpair();
select is((select count(*)::int from realtime.messages where topic = 'listen:' || :'cpl') + (select count(*)::int from public.listen_queue), 0, 'nor does a former partner');
select * from finish();
rollback;

-- M21G: Listen together (docs/design/14-music.md 8, decisions D-383 to D-390).
-- The server only knows where the song should be: which one, the place in it, and the moment that place was right.
-- Every phone works out the rest and tells its own Spotify.

create table public.listen_sessions (
  couple_id uuid primary key references public.couples(id) on delete cascade,
  id uuid not null default gen_random_uuid(),
  started_by uuid not null references public.profiles(id) on delete cascade,
  created_at timestamptz not null default now(),
  -- both said yes; null while it is an invitation
  joined_at timestamptz,
  -- the first song began for both; null while a phone still loads
  began_at timestamptz,
  ended_at timestamptz,
  ended_by uuid references public.profiles(id) on delete set null,
  -- the row of listen_queue that is on
  current_id uuid not null,
  position_ms int not null default 0 check (position_ms between 0 and 36000000),
  playing boolean not null default false,
  -- when position_ms was right; a moment ahead when both phones are to start together
  changed_at timestamptz not null default now(),
  changed_by uuid references public.profiles(id) on delete set null,
  -- one more with every change: who presses Next names the one they saw
  seq int not null default 1
);

-- What was played and what comes next. The rows go with the next invitation.
create table public.listen_queue (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples(id) on delete cascade,
  added_by uuid not null references public.profiles(id) on delete cascade,
  service text not null check (service in ('spotify', 'youtube')),
  external_id text not null,
  title text check (char_length(title) between 1 and 80),
  artist text check (char_length(artist) between 1 and 80),
  place bigint generated always as identity,
  played_at timestamptz
);
create index listen_queue_couple_idx on public.listen_queue (couple_id, place);

create table private.listen_people (
  couple_id uuid not null references public.couples(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  seen_at timestamptz,
  -- since both said yes
  arrived_at timestamptz,
  ready boolean not null default false,
  primary key (couple_id, user_id)
);

alter table public.listen_sessions enable row level security;
alter table public.listen_queue enable row level security;
alter table private.listen_people enable row level security;
revoke all on public.listen_sessions, public.listen_queue from anon, authenticated;
revoke all on private.listen_people from public, anon, authenticated;
grant select on public.listen_sessions, public.listen_queue to authenticated;
create policy listen_sessions_read on public.listen_sessions for select to authenticated using (couple_id = (select private.my_couple_id()));
create policy listen_queue_read on public.listen_queue for select to authenticated using (couple_id = (select private.my_couple_id()));

-- The private channel: "read again", and hearts that are stored nowhere.
create policy listen_channel_read on realtime.messages for select to authenticated
  using (extension = 'broadcast' and (select realtime.topic()) = 'listen:' || (select private.my_couple_id())::text);
create policy listen_channel_write on realtime.messages for insert to authenticated
  with check (extension = 'broadcast' and (select realtime.topic()) = 'listen:' || (select private.my_couple_id())::text);

-- Reading ------------------------------------------------------------------------------------------------------------------

create function public.server_time() returns timestamptz
language sql volatile set search_path = ''
as $$ select clock_timestamp() $$;

create function private.is_dev_bot(p_user uuid) returns boolean
language sql stable security definer set search_path = ''
as $$ select exists (select 1 from private.dev_bots b where b.bot_id = p_user) $$;

-- When it ended, also when nobody said so: an invitation after 15 minutes, a session when a phone was silent for 90 seconds,
-- and 2 minutes after the last phone while the partner is still awaited.
create function private.listen_end(p_session public.listen_sessions) returns timestamptz
language sql stable security definer set search_path = ''
as $$
  select case
    when p_session.ended_at is not null then p_session.ended_at
    when p_session.joined_at is null then
      case when p_session.created_at < now() - interval '15 minutes' then p_session.created_at + interval '15 minutes' end
    else coalesce(
      (select min(p.seen_at) from private.listen_people p
       where p.couple_id = p_session.couple_id and p.arrived_at is not null and p_session.began_at is not null
         and not private.is_dev_bot(p.user_id)
         and (select count(*) from private.listen_people b where b.couple_id = p_session.couple_id and b.arrived_at is not null) > 1
         and p.seen_at < now() - interval '90 seconds'),
      (select max(p.seen_at) from private.listen_people p where p.couple_id = p_session.couple_id and not private.is_dev_bot(p.user_id)
       having max(p.seen_at) < now() - interval '2 minutes'))
  end
$$;

create function private.listen_card(p_song public.listen_queue) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.song_card(p_song.service, p_song.external_id, p_song.title, p_song.artist) || jsonb_build_object(
    'id', p_song.id, 'added_by', p_song.added_by,
    'duration_ms', (select t.duration_ms from public.music_tracks t where t.service = p_song.service and t.external_id = p_song.external_id))
$$;

create function private.listen_json(p_session public.listen_sessions) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_session) - 'couple_id' - 'current_id' - 'ended_at' || jsonb_build_object(
    'ended_at', e.at,
    'state', case when e.at is not null then 'over' when p_session.joined_at is null then 'invited'
                  when p_session.began_at is null then 'waiting' else 'on' end,
    'now', clock_timestamp(),
    'song', (select private.listen_card(q) from public.listen_queue q where q.id = p_session.current_id),
    'queue', coalesce((select jsonb_agg(private.listen_card(q) order by q.place) from public.listen_queue q
      where q.couple_id = p_session.couple_id and q.played_at is null), '[]'::jsonb),
    'played', (select count(*) from public.listen_queue q where q.couple_id = p_session.couple_id and q.played_at is not null),
    'here', coalesce((select jsonb_agg(p.user_id) from private.listen_people p
      where p.couple_id = p_session.couple_id and (p.arrived_at is not null or p_session.joined_at is null)), '[]'::jsonb),
    'can_play', coalesce((select jsonb_agg(m.user_id) from public.music_people m join public.couple_members c on c.user_id = m.user_id
      where c.couple_id = p_session.couple_id and c.left_at is null and m.can_play), '[]'::jsonb))
  from (select private.listen_end(p_session) as at) e
$$;

-- Changing -----------------------------------------------------------------------------------------------------------------

create function private.lock_listening(p_couple uuid) returns void
language sql set search_path = ''
as $$ select pg_advisory_xact_lock(hashtextextended('listen:' || p_couple::text, 0)) $$;

-- The session that still runs. One that ended silently is closed here, and then there is none.
create function private.running_listen(p_couple uuid) returns public.listen_sessions
language plpgsql security definer set search_path = ''
as $$
declare
  v_session public.listen_sessions;
  v_end timestamptz;
begin
  perform private.lock_listening(p_couple);
  select * into v_session from public.listen_sessions s where s.couple_id = p_couple;
  if v_session.id is null or v_session.ended_at is not null then
    return null;
  end if;
  v_end := private.listen_end(v_session);
  if v_end is null then
    return v_session;
  end if;
  update public.listen_sessions s set ended_at = v_end, ended_by = case when s.began_at is not null then (
    select p.user_id from private.listen_people p where p.couple_id = p_couple and p.arrived_at is not null
      and not private.is_dev_bot(p.user_id) order by p.seen_at limit 1) end
  where s.couple_id = p_couple;
  return null;
end
$$;

create function private.need_listen(p_couple uuid, p_joined boolean default true) returns public.listen_sessions
language plpgsql security definer set search_path = ''
as $$
declare
  v_session public.listen_sessions := private.running_listen(p_couple);
begin
  if v_session.id is null then
    raise exception 'FLOVE:EXPIRED';
  end if;
  if p_joined and v_session.joined_at is null then
    raise exception 'FLOVE:CONFLICT';
  end if;
  return v_session;
end
$$;

-- Puts one song on the list. Only what Spotify can play.
create function private.add_listen_song(p_couple uuid, p_user uuid, p_service text, p_external_id text, p_title text, p_artist text)
returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid;
begin
  perform private.check_track(p_service, p_external_id);
  if private.song_card(p_service, p_external_id, null, null) ->> 'spotify_id' is null then
    raise exception 'FLOVE:INVALID:song';
  end if;
  if (select count(*) from public.listen_queue q where q.couple_id = p_couple and q.played_at is null) >= 100 then
    raise exception 'FLOVE:LIMIT_REACHED:queue';
  end if;
  insert into public.listen_queue (couple_id, added_by, service, external_id, title, artist)
  values (p_couple, p_user, p_service, p_external_id, private.song_words(p_title, 80, 'title'), private.song_words(p_artist, 80, 'artist'))
  returning id into v_id;
  return v_id;
end
$$;

-- This song from this place on. A second ahead, so both phones can get ready and begin together.
create function private.start_listen_song(p_couple uuid, p_user uuid, p_song uuid, p_position_ms int default 0) returns void
language sql security definer set search_path = ''
as $$
  update public.listen_queue q set played_at = clock_timestamp() where q.id = p_song and q.couple_id = p_couple;
  update public.listen_sessions s
  set current_id = p_song, position_ms = p_position_ms, playing = true, changed_at = clock_timestamp() + interval '1 second',
      changed_by = p_user, seq = s.seq + 1
  where s.couple_id = p_couple;
$$;

create function private.now_listening(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$ select private.listen_json(s) from public.listen_sessions s where s.couple_id = p_couple $$;

create function private.join_listening(p_couple uuid, p_user uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_session public.listen_sessions := private.need_listen(p_couple, false);
  v_there boolean;
begin
  if v_session.joined_at is null then
    update public.listen_sessions s set joined_at = now(), seq = s.seq + 1 where s.couple_id = p_couple;
    -- who invited is there if their page is still open
    update private.listen_people p set arrived_at = now()
    where p.couple_id = p_couple and p.seen_at > now() - interval '45 seconds';
    select exists (select 1 from private.listen_people p where p.couple_id = p_couple and p.user_id = v_session.started_by
      and p.arrived_at is not null) into v_there;
    -- a push only for somebody who closed the page meanwhile
    perform private.emit(p_couple, p_user, case when v_there then 'listen_changed' else 'listen_joined' end, 'listen', v_session.id,
      '{}'::jsonb, v_there);
  end if;
  insert into private.listen_people as p (couple_id, user_id, seen_at, arrived_at) values (p_couple, p_user, now(), now())
  on conflict (couple_id, user_id) do update set seen_at = now(), arrived_at = coalesce(p.arrived_at, now());
end
$$;

-- Both arrived, and every phone that can start songs has this one ready: go.
create function private.begin_listening(p_couple uuid, p_user uuid, p_anyway boolean default false) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_session public.listen_sessions;
begin
  select * into v_session from public.listen_sessions s where s.couple_id = p_couple;
  if v_session.began_at is not null or v_session.joined_at is null then
    return;
  end if;
  if p_anyway or ((select count(*) from private.listen_people p where p.couple_id = p_couple and p.arrived_at is not null) >= 2
      and not exists (
        select 1 from private.listen_people p where p.couple_id = p_couple and not p.ready
          and coalesce((select m.can_play from public.music_people m where m.user_id = p.user_id), false))) then
    update public.listen_sessions s set began_at = now() where s.couple_id = p_couple;
    perform private.start_listen_song(p_couple, p_user, v_session.current_id, v_session.position_ms);
  end if;
end
$$;

-- What the app calls --------------------------------------------------------------------------------------------------------

-- An invitation. When my partner invited me already, this is my yes. While we listen, it is the next thing to hear.
create function public.invite_listen(
  p_service text, p_external_id text, p_title text default null, p_artist text default null, p_position_ms int default 0
) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_session public.listen_sessions := private.running_listen(v_couple);
  v_song uuid;
  v_told boolean;
begin
  if p_position_ms is null or p_position_ms not between 0 and 36000000 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  if v_session.id is not null and v_session.joined_at is null and v_session.started_by <> v_me then
    perform private.join_listening(v_couple, v_me);
    return private.now_listening(v_couple);
  end if;
  if v_session.joined_at is not null then
    v_song := private.add_listen_song(v_couple, v_me, p_service, p_external_id, p_title, p_artist);
    if v_session.began_at is null then
      update public.listen_sessions s set current_id = v_song, position_ms = p_position_ms, seq = s.seq + 1 where s.couple_id = v_couple;
      delete from public.listen_queue q where q.id = v_session.current_id;
      update public.listen_queue q set played_at = now() where q.id = v_song;
      update private.listen_people p set ready = false where p.couple_id = v_couple;
    else
      perform private.start_listen_song(v_couple, v_me, v_song, p_position_ms);
    end if;
    return private.now_listening(v_couple);
  end if;
  -- one push per 15 minutes, whoever gave up and tried again; Flove shows the banner either way
  v_told := exists (select 1 from public.feed_events e where e.couple_id = v_couple and e.actor_id = v_me and e.type = 'listen_invite'
    and e.created_at > now() - interval '15 minutes');
  delete from public.listen_queue q where q.couple_id = v_couple;
  delete from private.listen_people p where p.couple_id = v_couple;
  v_song := private.add_listen_song(v_couple, v_me, p_service, p_external_id, p_title, p_artist);
  update public.listen_queue q set played_at = now() where q.id = v_song;
  insert into public.listen_sessions as s (couple_id, started_by, current_id, position_ms, changed_by)
  values (v_couple, v_me, v_song, p_position_ms, v_me)
  on conflict (couple_id) do update set id = gen_random_uuid(), started_by = excluded.started_by, created_at = now(), joined_at = null,
    began_at = null, ended_at = null, ended_by = null, current_id = excluded.current_id, position_ms = excluded.position_ms,
    playing = false, changed_at = now(), changed_by = excluded.changed_by, seq = 1
  returning * into v_session;
  insert into private.listen_people (couple_id, user_id, seen_at) values (v_couple, v_me, now());
  perform private.emit(v_couple, v_me, case when v_told then 'listen_changed' else 'listen_invite' end, 'listen', v_session.id,
    '{}'::jsonb, v_told);
  return private.now_listening(v_couple);
end
$$;

create function public.join_listen() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  if (private.need_listen(v_couple, false)).started_by = v_me then
    raise exception 'FLOVE:CONFLICT';
  end if;
  perform private.join_listening(v_couple, v_me);
  return private.now_listening(v_couple);
end
$$;

-- The last one, or null. With p_here my page is open: said every 30 seconds, it keeps me in.
create function public.my_listen_session(p_here boolean default false) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_session public.listen_sessions := private.running_listen(v_couple);
begin
  if coalesce(p_here, false) and v_session.id is not null and (v_session.joined_at is not null or v_session.started_by = v_me) then
    insert into private.listen_people as p (couple_id, user_id, seen_at, arrived_at)
    values (v_couple, v_me, now(), case when v_session.joined_at is not null then now() end)
    on conflict (couple_id, user_id) do update set seen_at = now(), arrived_at = coalesce(p.arrived_at, excluded.arrived_at);
    perform private.begin_listening(v_couple, v_me);
  end if;
  return private.now_listening(v_couple);
end
$$;

-- play, pause, seek: the last one counts. next, ready: only about the state that p_seq names, so two taps are one.
create function public.set_listen_state(p_action text, p_position_ms int default null, p_seq int default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_session public.listen_sessions := private.need_listen(v_couple);
  v_next uuid;
begin
  if p_position_ms is not null and p_position_ms not between 0 and 36000000 then
    raise exception 'FLOVE:INVALID:position';
  end if;
  if p_action = 'ready' then
    if p_seq = v_session.seq then
      update private.listen_people p set ready = true where p.couple_id = v_couple and p.user_id = v_me;
      perform private.begin_listening(v_couple, v_me);
    end if;
  elsif p_action = 'start' then
    perform private.begin_listening(v_couple, v_me, true);
  elsif v_session.began_at is null then
    raise exception 'FLOVE:CONFLICT';
  elsif p_action = 'next' then
    if p_seq = v_session.seq then
      select q.id into v_next from public.listen_queue q where q.couple_id = v_couple and q.played_at is null order by q.place limit 1;
      if v_next is not null then
        perform private.start_listen_song(v_couple, v_me, v_next);
      else
        -- the list is empty: the song stays, at its beginning
        update public.listen_sessions s set position_ms = 0, playing = false, changed_at = clock_timestamp(), changed_by = v_me, seq = s.seq + 1
        where s.couple_id = v_couple;
      end if;
    end if;
  elsif p_action in ('play', 'pause', 'seek') then
    update public.listen_sessions s
    set position_ms = coalesce(p_position_ms, s.position_ms + case when s.playing
          then greatest(0, extract(epoch from clock_timestamp() - s.changed_at) * 1000)::int else 0 end),
        playing = case p_action when 'play' then true when 'pause' then false else s.playing end,
        changed_at = clock_timestamp(), changed_by = v_me, seq = s.seq + 1
    where s.couple_id = v_couple;
  else
    raise exception 'FLOVE:INVALID:action';
  end if;
  return private.now_listening(v_couple);
end
$$;

create function public.queue_listen(p_service text, p_external_id text, p_title text default null, p_artist text default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  perform private.need_listen(v_couple);
  perform private.add_listen_song(v_couple, v_me, p_service, p_external_id, p_title, p_artist);
  return private.now_listening(v_couple);
end
$$;

-- "Fill up from Our songs": ten that Spotify can play and that were not on tonight.
create function public.fill_listen() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  perform private.need_listen(v_couple);
  insert into public.listen_queue (couple_id, added_by, service, external_id, title, artist)
  select v_couple, x.shared_by, x.service, x.external_id, x.own_title, x.own_artist from (
    select distinct on (x.spotify_id) x.* from (
      select s.*, case when s.service = 'spotify' then s.external_id when t.spotify_sure then t.spotify_id end as spotify_id
      from public.songs s left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where s.couple_id = v_couple and s.service <> 'hum' and s.letter_id is null) x
    where x.spotify_id is not null and not exists (
      select 1 from public.listen_queue q where q.couple_id = v_couple
        and private.song_card(q.service, q.external_id, null, null) ->> 'spotify_id' = x.spotify_id)) x
  order by random() limit 10;
  return private.now_listening(v_couple);
end
$$;

create function public.drop_listen(p_id uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  perform private.need_listen(v_couple);
  delete from public.listen_queue q where q.id = p_id and q.couple_id = v_couple and q.played_at is null;
  return private.now_listening(v_couple);
end
$$;

-- I go, or "Not now". The music of my partner plays on.
create function public.leave_listen() returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_session public.listen_sessions := private.running_listen(v_couple);
begin
  if v_session.id is not null then
    update public.listen_sessions s set ended_at = now(), ended_by = v_me, seq = s.seq + 1 where s.couple_id = v_couple;
    perform private.emit(v_couple, v_me, 'listen_changed', 'listen', v_session.id, '{}'::jsonb, true);
  end if;
  return private.now_listening(v_couple);
end
$$;

-- "Keep these songs": what was played and is not in Our songs yet. Answers with how many are new.
create function public.keep_listened() returns int
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_song public.listen_queue;
  v_new int := 0;
begin
  perform private.lock_listening(v_couple);
  for v_song in select * from public.listen_queue q where q.couple_id = v_couple and q.played_at is not null order by q.played_at, q.place loop
    continue when private.kept_track(v_couple, private.song_card(v_song.service, v_song.external_id, null, null) ->> 'spotify_id') is not null;
    insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist)
    values (v_couple, v_song.added_by, v_song.service, v_song.external_id,
      case when not private.has_track(v_song.service, v_song.external_id) then v_song.title end,
      case when not private.has_track(v_song.service, v_song.external_id) then v_song.artist end);
    v_new := v_new + 1;
  end loop;
  if v_new > 0 then
    perform private.emit(v_couple, v_me, 'songs_changed', 'song', null, '{}'::jsonb, true);
  end if;
  return v_new;
end
$$;

-- Push ---------------------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check check (open_target in (
  'home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter', 'event', 'round', 'checkin',
  'dates', 'location', 'map', 'song', 'songs', 'guess', 'who', 'listen'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('listen_invite', 'notif_listen_invite_title', 'notif_listen_invite_body', 'listen', false),
  ('listen_joined', 'notif_listen_joined_title', 'notif_listen_joined_body', 'listen', false);

-- Export: the songs I put on in the last session -----------------------------------------------------------------------------

alter function private.export_own_extras(uuid) rename to export_own_extras_m21f;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21f(p_couple) || jsonb_build_object('my_songs_for_listening_together', coalesce((
    select jsonb_agg(jsonb_build_object('title', c.card ->> 'title', 'artist', c.card ->> 'artist', 'played_at', q.played_at) order by q.place)
    from public.listen_queue q, lateral (select private.song_card(q.service, q.external_id, q.title, q.artist) as card) c
    where q.couple_id = p_couple and q.added_by = auth.uid()), '[]'::jsonb))
$$;

-- Test partner: invites, joins, pauses or plays, skips, leaves. Its phone counts as open and ready ------------------------------

alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21f;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_session public.listen_sessions;
begin
  if p_action not in ('listen_invite', 'listen_join', 'listen_pause', 'listen_next', 'listen_leave') then
    return private.dev_run_action_m21f(p_caller, p_bot, p_action, p_args);
  end if;
  v_session := private.running_listen(v_couple);
  if p_action = 'listen_invite' then
    if v_session.id is not null then
      return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
    end if;
    perform public.invite_listen('spotify', '4cOdK2wGLETKBW3PvgPWqT', 'Never Gonna Give You Up', 'Rick Astley');
    update private.listen_people p set ready = true where p.couple_id = v_couple and p.user_id = p_bot;
    return jsonb_build_object('action', p_action, 'result', 'ok');
  end if;
  if v_session.id is null or (p_action = 'listen_join') <> (v_session.joined_at is null)
     or (p_action = 'listen_join' and v_session.started_by = p_bot)
     or (p_action in ('listen_pause', 'listen_next') and v_session.began_at is null) then
    return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
  end if;
  if p_action = 'listen_join' then
    perform public.join_listen();
    perform public.set_listen_state('ready', p_seq => v_session.seq + 1);
  elsif p_action = 'listen_leave' then
    perform public.leave_listen();
  else
    perform public.set_listen_state(case when p_action = 'listen_next' then 'next' when v_session.playing then 'pause' else 'play' end,
      p_seq => v_session.seq);
    -- its phone sends no broadcast
    perform private.emit(v_couple, p_bot, 'listen_changed', 'listen', v_session.id, '{}'::jsonb, true);
  end if;
  return jsonb_build_object('action', p_action, 'result', 'ok');
end
$$;

alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_m21f;
create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language sql set search_path = ''
as $$
  select private.dev_pending_actions_m21f(p_caller, p_bot)
    || case when exists (select 1 from public.listen_sessions s join public.couple_members m on m.couple_id = s.couple_id and m.left_at is null
         where m.user_id = p_bot and s.started_by = p_caller and s.joined_at is null and private.listen_end(s) is null)
       then array['listen_join'] else '{}' end
$$;

-- Who may call what ----------------------------------------------------------------------------------------------------------

revoke execute on function
  public.server_time(), public.invite_listen(text, text, text, text, int), public.join_listen(), public.my_listen_session(boolean),
  public.set_listen_state(text, int, int), public.queue_listen(text, text, text, text), public.fill_listen(), public.drop_listen(uuid),
  public.leave_listen(), public.keep_listened() from public, anon;
grant execute on function
  public.server_time(), public.invite_listen(text, text, text, text, int), public.join_listen(), public.my_listen_session(boolean),
  public.set_listen_state(text, int, int), public.queue_listen(text, text, text, text), public.fill_listen(), public.drop_listen(uuid),
  public.leave_listen(), public.keep_listened() to authenticated;
revoke execute on function
  private.is_dev_bot(uuid), private.listen_end(public.listen_sessions), private.listen_card(public.listen_queue),
  private.listen_json(public.listen_sessions), private.lock_listening(uuid), private.running_listen(uuid), private.need_listen(uuid, boolean),
  private.add_listen_song(uuid, uuid, text, text, text, text), private.start_listen_song(uuid, uuid, uuid, int), private.now_listening(uuid),
  private.join_listening(uuid, uuid), private.begin_listening(uuid, uuid, boolean),
  private.export_own_extras_m21f(uuid), private.dev_run_action(uuid, uuid, text, jsonb), private.dev_pending_actions(uuid, uuid)
  from public, anon, authenticated;
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;

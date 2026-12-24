-- M21A: songs on Home and Our songs (docs/design/14-music.md 4, decisions D-S01 to D-S04, D-S12, D-S13).
-- The phone sends a service and an id, never a title that counts as the track's own, a cover or a web address.

-- Tables ----------------------------------------------------------------------------------------------------------------

-- What a service says about a track. One row per track, shared by every song that uses it; the Edge Function writes it.
create table public.music_tracks (
  service text not null check (service in ('spotify', 'youtube')),
  external_id text not null check (char_length(external_id) between 1 and 40),
  title text not null check (char_length(title) between 1 and 300),
  artist text check (char_length(artist) between 1 and 300),
  cover_url text check (cover_url ~ '^https://' and char_length(cover_url) <= 500),
  cover_w int check (cover_w > 0),
  cover_h int check (cover_h > 0),
  duration_ms int check (duration_ms > 0),
  fetched_at timestamptz not null default now(),
  primary key (service, external_id)
);

create table public.songs (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples(id) on delete cascade,
  shared_by uuid not null references public.profiles(id) on delete cascade,
  service text not null check (service in ('spotify', 'youtube')),
  external_id text not null,
  own_title text check (char_length(own_title) between 1 and 80),
  own_artist text check (char_length(own_artist) between 1 and 80),
  note text check (char_length(note) between 1 and 280),
  -- the couple day this is Today's song of; null for a song that is only in Our songs
  day date,
  created_at timestamptz not null default now()
);
create index songs_couple_created_idx on public.songs (couple_id, created_at desc);
create index songs_track_idx on public.songs (service, external_id);
create unique index songs_one_pick_a_day on public.songs (couple_id, shared_by, day) where day is not null;

create table public.song_reactions (
  song_id uuid not null references public.songs(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  reaction text not null check (reaction in ('love', 'feels', 'fire')),
  created_at timestamptz not null default now(),
  primary key (song_id, user_id)
);

-- Song of the moment: one row per person, replaced by the next one (D-S12).
create table public.moment_songs (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  couple_id uuid not null references public.couples(id) on delete cascade,
  service text not null check (service in ('spotify', 'youtube')),
  external_id text not null,
  own_title text check (char_length(own_title) between 1 and 80),
  own_artist text check (char_length(own_artist) between 1 and 80),
  note text check (char_length(note) between 1 and 280),
  source text not null check (source in ('spotify_now', 'picked')),
  set_at timestamptz not null default now()
);
create index moment_songs_couple_idx on public.moment_songs (couple_id);

-- How often somebody changed it today: a number, not which songs.
create table private.moment_song_counts (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  day date not null,
  changes int not null
);
alter table private.moment_song_counts enable row level security;

alter table public.music_tracks enable row level security;
alter table public.songs enable row level security;
alter table public.song_reactions enable row level security;
alter table public.moment_songs enable row level security;
revoke all on public.music_tracks, public.songs, public.song_reactions, public.moment_songs from anon, authenticated;
grant select on public.music_tracks, public.songs, public.song_reactions, public.moment_songs to authenticated;

create policy songs_read on public.songs for select to authenticated
  using (couple_id = (select private.my_couple_id()));
create policy song_reactions_read on public.song_reactions for select to authenticated
  using (exists (select 1 from public.songs s where s.id = song_id and s.couple_id = (select private.my_couple_id())));
create policy moment_songs_read on public.moment_songs for select to authenticated
  using (couple_id = (select private.my_couple_id()));
-- only for a song the reader can see: the row policies of both tables apply here too
create policy music_tracks_read on public.music_tracks for select to authenticated
  using (exists (select 1 from public.songs s where s.service = music_tracks.service and s.external_id = music_tracks.external_id)
    or exists (select 1 from public.moment_songs m where m.service = music_tracks.service and m.external_id = music_tracks.external_id));

-- Switches ----------------------------------------------------------------------------------------------------------------

-- Off only when app_config says so: a plain off switch for the day something breaks (14-music.md 3).
create function private.music_on(p_name text) returns boolean
language sql stable security definer set search_path = ''
as $$ select not exists (select 1 from public.app_config c where c.key = 'music_' || p_name and c.value = 'false'::jsonb) $$;

-- The same for the Edge Function, which can only call the public schema.
create function public.music_switches(p_names text[]) returns jsonb
language sql stable security definer set search_path = ''
as $$ select coalesce(jsonb_object_agg(n, private.music_on(n)), '{}'::jsonb) from unnest(p_names) n $$;

-- What a service answered. A lookup without artist or length (oEmbed) keeps the ones an earlier lookup found.
create function public.save_music_track(
  p_service text, p_external_id text, p_title text, p_artist text default null, p_cover_url text default null,
  p_cover_w int default null, p_cover_h int default null, p_duration_ms int default null
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.check_track(p_service, p_external_id);
  insert into public.music_tracks as t (service, external_id, title, artist, cover_url, cover_w, cover_h, duration_ms)
  values (p_service, p_external_id, p_title, p_artist, p_cover_url,
    case when p_cover_url is not null then p_cover_w end, case when p_cover_url is not null then p_cover_h end, p_duration_ms)
  on conflict (service, external_id) do update set
    title = excluded.title, artist = coalesce(excluded.artist, t.artist),
    cover_url = coalesce(excluded.cover_url, t.cover_url),
    cover_w = case when excluded.cover_url is null then t.cover_w else excluded.cover_w end,
    cover_h = case when excluded.cover_url is null then t.cover_h else excluded.cover_h end,
    duration_ms = coalesce(excluded.duration_ms, t.duration_ms), fetched_at = now();
end
$$;

-- Checks shared by every write ----------------------------------------------------------------------------------------------

create function private.check_track(p_service text, p_external_id text) returns void
language plpgsql immutable set search_path = ''
as $$
begin
  if p_service is null or p_service not in ('spotify', 'youtube') then
    raise exception 'FLOVE:INVALID:service';
  end if;
  if p_external_id is null
     or (p_service = 'spotify' and p_external_id !~ '^[A-Za-z0-9]{22}$')
     or (p_service = 'youtube' and p_external_id !~ '^[A-Za-z0-9_-]{11}$') then
    raise exception 'FLOVE:INVALID:link';
  end if;
end
$$;

-- Own words: trimmed, null when empty.
create function private.song_words(p_text text, p_max int, p_field text) returns text
language plpgsql immutable set search_path = ''
as $$
declare
  v_text text := nullif(btrim(p_text, E' \t\r\n'), '');
begin
  if char_length(v_text) > p_max then
    raise exception 'FLOVE:INVALID:%', p_field;
  end if;
  return v_text;
end
$$;

create function private.has_track(p_service text, p_external_id text) returns boolean
language sql stable security definer set search_path = ''
as $$ select exists (select 1 from public.music_tracks t where t.service = p_service and t.external_id = p_external_id) $$;

-- One write per person at a time, so a double tap can't make two picks of one day or pass a limit.
create function private.lock_songs(p_user uuid) returns void
language sql set search_path = ''
as $$ select pg_advisory_xact_lock(hashtextextended('songs:' || p_user::text, 0)) $$;

-- What the app reads --------------------------------------------------------------------------------------------------------

create function private.track_json(p_service text, p_external_id text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('title', t.title, 'artist', t.artist, 'cover_url', t.cover_url, 'cover_w', t.cover_w, 'cover_h', t.cover_h,
    'duration_ms', t.duration_ms, 'fetched_at', t.fetched_at)
  from public.music_tracks t where t.service = p_service and t.external_id = p_external_id
$$;

create function private.song_json(p_song public.songs) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_song) - 'couple_id' || jsonb_build_object(
    'track', private.track_json(p_song.service, p_song.external_id),
    'reactions', coalesce((
      select jsonb_agg(jsonb_build_object('user_id', r.user_id, 'reaction', r.reaction, 'created_at', r.created_at) order by r.created_at)
      from public.song_reactions r where r.song_id = p_song.id), '[]'::jsonb))
$$;

create function private.moment_json(p_moment public.moment_songs) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_moment) - 'couple_id' || jsonb_build_object(
    'track', private.track_json(p_moment.service, p_moment.external_id),
    -- the heart: this person's song is in Our songs already
    'kept', exists (select 1 from public.songs s where s.couple_id = p_moment.couple_id and s.shared_by = p_moment.user_id
      and s.service = p_moment.service and s.external_id = p_moment.external_id))
$$;

create function public.today_songs() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
  v_day date := public.couple_today(v_couple);
begin
  return jsonb_build_object('day', v_day, 'next_day_start', public.couple_next_day_start(v_couple),
    'songs', coalesce((select jsonb_agg(private.song_json(s) order by s.created_at)
                       from public.songs s where s.couple_id = v_couple and s.day = v_day), '[]'::jsonb));
end
$$;

create function public.moment_songs() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  return coalesce((select jsonb_agg(private.moment_json(m) order by m.set_at)
                   from public.moment_songs m where m.couple_id = v_couple), '[]'::jsonb);
end
$$;

create function public.song_list(p_before timestamptz default null, p_limit int default 100) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_couple uuid := private.require_couple();
begin
  return coalesce((
    select jsonb_agg(private.song_json(q) order by q.created_at desc, q.id desc)
    from (select s.* from public.songs s
          where s.couple_id = v_couple and (p_before is null or s.created_at < p_before)
          order by s.created_at desc, s.id desc limit least(greatest(coalesce(p_limit, 100), 1), 200)) q), '[]'::jsonb);
end
$$;

-- Writes ---------------------------------------------------------------------------------------------------------------------

create function public.share_song(
  p_service text, p_external_id text, p_title text default null, p_artist text default null, p_note text default null,
  p_today boolean default false
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_today date := public.couple_today(v_couple);
  v_title text := private.song_words(p_title, 80, 'title');
  v_artist text := private.song_words(p_artist, 80, 'artist');
  v_note text := private.song_words(p_note, 280, 'note');
  v_pick boolean := coalesce(p_today, false);
  v_id uuid;
begin
  perform private.check_track(p_service, p_external_id);
  if v_title is null and not private.has_track(p_service, p_external_id) then
    raise exception 'FLOVE:INVALID:title';
  end if;
  perform private.lock_songs(v_me);
  if (select count(*) from public.songs s where s.shared_by = v_me and s.couple_id = v_couple
        and private.couple_day_at(v_couple, s.created_at) = v_today and s.created_at > now() - interval '3 days') >= 50 then
    raise exception 'FLOVE:LIMIT_REACHED:songs';
  end if;
  if v_pick then
    -- the earlier pick stays in Our songs
    update public.songs s set day = null where s.couple_id = v_couple and s.shared_by = v_me and s.day = v_today;
  end if;
  insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist, note, day)
  values (v_couple, v_me, p_service, p_external_id, v_title, v_artist, v_note, case when v_pick then v_today end)
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'song_shared', 'song', v_id, jsonb_build_object('today', v_pick));
  return v_id;
end
$$;

create function public.edit_song(p_id uuid, p_title text default null, p_artist text default null, p_note text default null) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_title text := private.song_words(p_title, 80, 'title');
  v_song public.songs;
begin
  select * into v_song from public.songs s where s.id = p_id and s.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_song.shared_by <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if v_title is null and not private.has_track(v_song.service, v_song.external_id) then
    raise exception 'FLOVE:INVALID:title';
  end if;
  update public.songs s set own_title = v_title, own_artist = private.song_words(p_artist, 80, 'artist'),
    note = private.song_words(p_note, 280, 'note')
  where s.id = p_id;
  perform private.emit(v_couple, v_me, 'songs_changed', 'song', p_id, '{}'::jsonb, true);
end
$$;

create function public.delete_song(p_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_by uuid;
begin
  select s.shared_by into v_by from public.songs s where s.id = p_id and s.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_by <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  delete from public.songs s where s.id = p_id;
  perform private.emit(v_couple, v_me, 'songs_changed', 'song', p_id, '{}'::jsonb, true);
end
$$;

-- Null takes it back. Only the first reaction to a song is news; every other change just refreshes the other phone.
create function public.react_song(p_id uuid, p_reaction text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_by uuid;
  v_news boolean;
begin
  if p_reaction is not null and p_reaction not in ('love', 'feels', 'fire') then
    raise exception 'FLOVE:INVALID:reaction';
  end if;
  select s.shared_by into v_by from public.songs s where s.id = p_id and s.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_by = v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if p_reaction is null then
    delete from public.song_reactions r where r.song_id = p_id and r.user_id = v_me;
  else
    insert into public.song_reactions as r (song_id, user_id, reaction) values (p_id, v_me, p_reaction)
    on conflict (song_id, user_id) do update set reaction = excluded.reaction;
  end if;
  v_news := p_reaction is not null and not exists (
    select 1 from public.feed_events e where e.couple_id = v_couple and e.type = 'song_reacted' and e.subject_id = p_id);
  if v_news then
    perform private.emit(v_couple, v_me, 'song_reacted', 'song', p_id, jsonb_build_object('reaction', p_reaction));
  else
    perform private.emit(v_couple, v_me, 'songs_changed', 'song', p_id, '{}'::jsonb, true);
  end if;
end
$$;

-- p_set_at is for Undo: the song that was up before comes back with its own time, never one in the future.
create function public.set_moment_song(
  p_service text, p_external_id text, p_title text default null, p_artist text default null, p_note text default null,
  p_source text default 'picked', p_set_at timestamptz default null
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_today date := public.couple_today(v_couple);
  v_title text := private.song_words(p_title, 80, 'title');
  v_artist text := private.song_words(p_artist, 80, 'artist');
  v_note text := private.song_words(p_note, 280, 'note');
  v_changes int;
begin
  perform private.check_track(p_service, p_external_id);
  if p_source is null or p_source not in ('spotify_now', 'picked') then
    raise exception 'FLOVE:INVALID:source';
  end if;
  if v_title is null and not private.has_track(p_service, p_external_id) then
    raise exception 'FLOVE:INVALID:title';
  end if;
  insert into private.moment_song_counts as c (user_id, day, changes) values (v_me, v_today, 1)
  on conflict (user_id) do update set day = excluded.day, changes = case when c.day = excluded.day then c.changes + 1 else 1 end
  returning changes into v_changes;
  if v_changes > 100 then
    raise exception 'FLOVE:LIMIT_REACHED:moment_songs';
  end if;
  insert into public.moment_songs as m (user_id, couple_id, service, external_id, own_title, own_artist, note, source, set_at)
  values (v_me, v_couple, p_service, p_external_id, v_title, v_artist, v_note, p_source, least(coalesce(p_set_at, now()), now()))
  on conflict (user_id) do update set couple_id = excluded.couple_id, service = excluded.service, external_id = excluded.external_id,
    own_title = excluded.own_title, own_artist = excluded.own_artist, note = excluded.note, source = excluded.source, set_at = excluded.set_at;
  perform private.emit(v_couple, v_me, 'songs_changed', null, null, '{}'::jsonb, true);
end
$$;

create function public.clear_moment_song() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  delete from public.moment_songs m where m.user_id = v_me and m.couple_id = v_couple;
  if found then
    perform private.emit(v_couple, v_me, 'songs_changed', null, null, '{}'::jsonb, true);
  end if;
end
$$;

-- Puts that person's Song of the moment into Our songs under their name. A track they have there already is kept already.
create function public.keep_moment_song(p_user uuid) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_moment public.moment_songs;
  v_id uuid;
begin
  select * into v_moment from public.moment_songs m where m.user_id = p_user and m.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  select s.id into v_id from public.songs s
  where s.couple_id = v_couple and s.shared_by = p_user and s.service = v_moment.service and s.external_id = v_moment.external_id
  order by s.created_at desc limit 1;
  if v_id is not null then
    return v_id;
  end if;
  insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist, note)
  values (v_couple, p_user, v_moment.service, v_moment.external_id, v_moment.own_title, v_moment.own_artist, v_moment.note)
  returning id into v_id;
  perform private.emit(v_couple, v_me, 'songs_changed', 'song', v_id, '{}'::jsonb, true);
  return v_id;
end
$$;

-- Push ------------------------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check check (open_target in (
  'home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter', 'event', 'round', 'checkin',
  'dates', 'location', 'map', 'song', 'songs'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject)
values ('song_shared', 'notif_song_shared_title', 'notif_song_shared_body', 'song', true);

-- As before (20261231240000 and later), with one push for songs per person and couple day and a title for a picked one.
create or replace function private.enqueue_push() returns trigger
language plpgsql security definer set search_path = ''
as $$
declare
  v_push private.push_types;
  v_recipient uuid;
  v_actor_name text;
  v_pref boolean;
  v_status text;
  v_key text;
  v_link text;
  v_collapse text;
  v_args jsonb;
  v_body_key text;
  v_title_key text;
  v_just_me boolean;
  v_id uuid;
begin
  select pt.* into v_push from private.push_types pt where pt.type = new.type;
  if not found then
    return new;
  end if;

  select p.display_name into v_actor_name from public.profiles p where p.id = new.actor_id;
  v_link := case
    when new.type = 'thread_message' then
      case when new.subject_type = 'question' and new.subject_id is not null
        then 'flove://open/question/' || new.subject_id::text
        when new.subject_type = 'letter' and new.subject_id is not null
        then 'flove://open/letter/' || new.subject_id::text
        when new.subject_type = 'game' and new.payload ? 'round_id'
        then 'flove://open/round/' || (new.payload ->> 'round_id') || '/' || new.subject_id::text
        when new.subject_type = 'checkin' and new.payload ? 'checkin_id'
        then 'flove://open/checkin/' || (new.payload ->> 'checkin_id') || '/' || new.subject_id::text
        else 'flove://open/home' end
    else 'flove://open/' || v_push.open_target
      || case when v_push.with_subject and new.subject_id is not null then '/' || new.subject_id::text else '' end
  end;
  v_collapse := case
    when new.type = 'thread_message' and new.subject_id is not null then 'thread:' || new.subject_id::text
    -- "ready to reveal" replaces "your turn" of the same round
    when new.type in ('game_turn', 'game_finished', 'game_nudge') then 'game:' || new.subject_id::text
    when new.type = 'date_idea_match' then 'date:' || new.subject_id::text
    -- "left Home" replaces "arrived at Home"
    when new.type in ('place_arrive', 'place_leave') then 'place:' || new.subject_id::text
    -- "is there" replaces "is almost there", which replaces "is on the way"
    when new.type in ('trip_started', 'trip_near', 'trip_arrived') then 'trip:' || new.actor_id::text
    else new.type end;
  v_args := case when new.actor_id is null then '{}'::jsonb
                 else jsonb_build_object('name', coalesce(v_actor_name, '')) end;
  if new.type = 'mood_set' and new.payload ? 'mood' then
    v_args := v_args || jsonb_build_object('mood', new.payload ->> 'mood');
  end if;
  -- M2 (review M11): the ask names the memory ("Ada would love to read your side of 'Kaş'").
  if new.type = 'memory_side_asked' and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M13: the event's title, for "Deniz planned Dinner"
  if new.type in ('event_created', 'event_updated') and new.payload ? 'title' then
    v_args := v_args || jsonb_build_object('title', new.payload ->> 'title');
  end if;
  -- M14: the deck's title and the type, for "Little Things is ready to reveal"
  if new.type in ('game_turn', 'game_finished', 'game_nudge') then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''), 'type', coalesce(new.payload ->> 'type', ''));
  end if;
  -- M16: the idea's title, for "You both want: Pottery class"; M20: the place's name
  if new.type in ('date_idea_match', 'place_arrive', 'place_leave') then
    v_args := v_args || jsonb_build_object('title', coalesce(new.payload ->> 'title', ''));
  end if;
  -- M3 (review M13): a moved event whose answer was taken back asks for a new one
  v_body_key := case when new.type = 'event_updated' and new.payload ? 'reanswer'
    then 'notif_event_updated_reanswer_body'
    -- M16: the second of us to finish the check-in opens it
    when new.type = 'checkin_done' and new.payload ->> 'both' = 'true' then 'notif_checkin_open_body'
    else v_push.body_key end;

  -- A "Just me" event (D-206): only its creator attends, and the partner still hears that it was added.
  v_just_me := new.type in ('event_created', 'event_updated')
    and exists (select 1 from public.events ev where ev.id = new.subject_id and ev.who = 'me');

  for v_recipient in
    select cm.user_id
    from public.couple_members cm
    where cm.couple_id = new.couple_id and cm.left_at is null and cm.user_id is distinct from new.actor_id
      and (new.only_for is null or cm.user_id = new.only_for)
      -- M13: a changed event is pushed only to the people it is for; a new one also tells the partner of a
      -- "Just me" event (D-181, D-206)
      and (new.type <> 'event_updated' or private.is_event_attendee(new.subject_id, cm.user_id))
  loop
    v_key := case new.type
      when 'question_answered' then 'question_answered:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      when 'new_day' then 'new_day:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      -- M21A: only the first song of the day rings
      when 'song_shared' then 'song_shared:' || new.couple_id::text || ':' || new.day::text || ':' || v_recipient::text
      else new.type || ':' || new.id::text || ':' || v_recipient::text
    end;

    select (n.types ->> new.type)::boolean into v_pref
    from public.notification_prefs n where n.user_id = v_recipient;
    v_status := case when coalesce(v_pref, true) then 'pending' else 'skipped' end;

    v_title_key := v_push.title_key;
    -- M20: the second yes starts the sharing
    if new.type = 'location_consent_changed' and new.payload ->> 'both' = 'true' then
      v_title_key := 'notif_location_on_title';
      v_body_key := 'notif_location_on_body';
    end if;
    -- M21A: which one is never said; "picked today's song" or "shared a song"
    if new.type = 'song_shared' and new.payload ->> 'today' = 'true' then
      v_title_key := 'notif_song_today_title';
    end if;
    if new.type = 'event_created' and v_just_me and not private.is_event_attendee(new.subject_id, v_recipient) then
      v_title_key := 'notif_event_added_title';
    end if;

    insert into public.notification_outbox (
      user_id, feed_event_id, kind, title_key, body_key, body_args, open_link, collapse_key,
      silent, quiet, dedupe_key, status, next_attempt_at
    ) values (
      v_recipient, new.id, new.type, v_title_key, v_body_key, v_args,
      v_link, v_collapse, (private.quiet_now(v_recipient, now()) and new.type not in ('trip_started', 'trip_near', 'trip_arrived'))
        -- M20: a pause, a stop and a changed place only wake the phone; nobody is told off by a notification
        or new.type = 'location_changed' or (new.type = 'location_consent_changed' and new.payload ->> 'on' = 'false'),
      -- somebody on the way to me is news also in quiet hours, but without a sound
      new.type in ('trip_started', 'trip_near', 'trip_arrived') and private.quiet_now(v_recipient, now()), v_key, v_status, now()
    )
    on conflict (dedupe_key) do nothing
    returning id into v_id;

    if v_id is not null and v_status = 'pending' then
      perform private.post_push(v_id);
    end if;
  end loop;
  return new;
end
$$;

-- Export (4.12) --------------------------------------------------------------------------------------------------------------

create function private.song_link(p_service text, p_external_id text) returns text
language sql immutable set search_path = ''
as $$
  select case p_service when 'spotify' then 'https://open.spotify.com/track/' else 'https://music.youtube.com/watch?v=' end || p_external_id
$$;

-- What I shared and how I reacted, also from earlier couples. My partner's songs are named only by my reaction to them.
alter function private.export_own_extras(uuid) rename to export_own_extras_m20;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m20(p_couple) || jsonb_build_object(
    'my_songs', coalesce((
      select jsonb_agg(jsonb_build_object('title', coalesce(s.own_title, t.title), 'artist', coalesce(s.own_artist, t.artist),
        'line', s.note, 'link', private.song_link(s.service, s.external_id), 'todays_song_on', s.day, 'at', s.created_at) order by s.created_at)
      from public.songs s left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where s.couple_id = p_couple and s.shared_by = auth.uid()), '[]'::jsonb),
    'my_song_reactions', coalesce((
      select jsonb_agg(jsonb_build_object('title', coalesce(s.own_title, t.title), 'reaction', r.reaction, 'at', r.created_at) order by r.created_at)
      from public.song_reactions r join public.songs s on s.id = r.song_id
      left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where s.couple_id = p_couple and r.user_id = auth.uid()), '[]'::jsonb),
    'my_song_of_the_moment', (
      select jsonb_build_object('title', coalesce(m.own_title, t.title), 'artist', coalesce(m.own_artist, t.artist), 'line', m.note,
        'link', private.song_link(m.service, m.external_id), 'at', m.set_at)
      from public.moment_songs m left join public.music_tracks t on t.service = m.service and t.external_id = m.external_id
      where m.couple_id = p_couple and m.user_id = auth.uid()))
$$;

-- Who may call what ------------------------------------------------------------------------------------------------------------

revoke execute on function
  public.today_songs(), public.moment_songs(), public.song_list(timestamptz, int),
  public.share_song(text, text, text, text, text, boolean), public.edit_song(uuid, text, text, text), public.delete_song(uuid),
  public.react_song(uuid, text), public.set_moment_song(text, text, text, text, text, text, timestamptz),
  public.clear_moment_song(), public.keep_moment_song(uuid) from public, anon;
grant execute on function
  public.today_songs(), public.moment_songs(), public.song_list(timestamptz, int),
  public.share_song(text, text, text, text, text, boolean), public.edit_song(uuid, text, text, text), public.delete_song(uuid),
  public.react_song(uuid, text), public.set_moment_song(text, text, text, text, text, text, timestamptz),
  public.clear_moment_song(), public.keep_moment_song(uuid) to authenticated;
-- the Edge Function `music` only
revoke execute on function
  public.save_music_track(text, text, text, text, text, int, int, int), public.music_switches(text[]) from public, anon, authenticated;
grant execute on function
  public.save_music_track(text, text, text, text, text, int, int, int), public.music_switches(text[]) to service_role;
revoke execute on function
  private.music_on(text), private.check_track(text, text), private.song_words(text, int, text), private.has_track(text, text),
  private.lock_songs(uuid), private.track_json(text, text), private.song_json(public.songs), private.moment_json(public.moment_songs),
  private.song_link(text, text), private.enqueue_push() from public, anon, authenticated;
grant execute on function private.music_on(text) to service_role;
-- the export runs as the reader and needs it
revoke execute on function private.export_own_extras_m20(uuid) from public, anon, authenticated;
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;

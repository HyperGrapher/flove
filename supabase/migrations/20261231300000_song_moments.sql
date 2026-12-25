-- M21C: songs on memories, in letters and "Our song"; what the search and the Spotify version of a song need
-- (docs/design/14-music.md 4, 5.4, 5.5, decisions D-S03, D-S05, D-354 to D-356).

-- Columns -----------------------------------------------------------------------------------------------------------------

alter table public.songs add column letter_id uuid references public.letters(id) on delete cascade;
create index songs_letter_idx on public.songs (letter_id) where letter_id is not null;
alter table public.memories add column song_id uuid references public.songs(id) on delete set null;
create index memories_song_idx on public.memories (song_id) where song_id is not null;
-- here and not on `letters`: the receiver of a sealed letter must not learn that it has a song (like the photo, D-155)
alter table public.letter_bodies add column song_id uuid references public.songs(id) on delete set null;
create index letter_bodies_song_idx on public.letter_bodies (song_id) where song_id is not null;
alter table public.couples add column our_song_id uuid references public.songs(id) on delete set null;
create index couples_our_song_idx on public.couples (our_song_id) where our_song_id is not null;

-- The same song at Spotify, for a track of YouTube Music. matched_at without spotify_id: Spotify doesn't have it.
alter table public.music_tracks
  add column spotify_id text check (spotify_id ~ '^[A-Za-z0-9]{22}$'),
  add column spotify_sure boolean,
  add column matched_at timestamptz,
  add constraint music_tracks_match check (service = 'youtube' or (spotify_id is null and matched_at is null)),
  add constraint music_tracks_sure check ((spotify_id is null) = (spotify_sure is null));

-- A song in a letter that is still closed -------------------------------------------------------------------------------------

-- Only the sender knows of it, in every way there is: the row, its reactions, its track, the lists and the numbers.
create function private.song_open(p_song public.songs, p_reader uuid) returns boolean
language sql immutable set search_path = ''
as $$ select p_song.letter_id is null or p_song.shared_by = p_reader $$;

drop policy songs_read on public.songs;
create policy songs_read on public.songs for select to authenticated
  using (couple_id = (select private.my_couple_id()) and (letter_id is null or shared_by = (select auth.uid())));
-- the policies of song_reactions and music_tracks ask `songs`, so this one hides those rows too

-- Whatever delivers a letter opens its song in the same transaction. It counts as shared now, so it stands on top.
create function private.open_letter_song() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  update public.songs s set letter_id = null, created_at = now() where s.letter_id = new.id;
  if found then
    perform private.emit(new.couple_id, new.from_user, 'songs_changed', null, null, '{}'::jsonb, true);
  end if;
  return null;
end
$$;
create trigger letters_open_song after update of status on public.letters
  for each row when (old.status in ('draft', 'sealed') and new.status in ('delivered', 'opened'))
  execute function private.open_letter_song();

create or replace function private.track_json(p_service text, p_external_id text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('title', t.title, 'artist', t.artist, 'cover_url', t.cover_url, 'cover_w', t.cover_w, 'cover_h', t.cover_h,
    'duration_ms', t.duration_ms, 'fetched_at', t.fetched_at, 'matched_at', t.matched_at,
    'spotify', case when t.spotify_id is not null then jsonb_build_object('id', t.spotify_id, 'sure', t.spotify_sure,
      'title', v.title, 'artist', v.artist, 'cover_url', v.cover_url, 'duration_ms', v.duration_ms) end)
  from public.music_tracks t
  left join public.music_tracks v on v.service = 'spotify' and v.external_id = t.spotify_id
  where t.service = p_service and t.external_id = p_external_id
$$;

create or replace function private.moment_json(p_moment public.moment_songs) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_moment) - 'couple_id' || jsonb_build_object(
    'track', private.track_json(p_moment.service, p_moment.external_id),
    -- the heart: this person's song is in Our songs already
    'kept', exists (select 1 from public.songs s where s.couple_id = p_moment.couple_id and s.shared_by = p_moment.user_id
      and s.service = p_moment.service and s.external_id = p_moment.external_id and s.letter_id is null))
$$;

create or replace function public.song_list(p_before timestamptz default null, p_limit int default 100) returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  return coalesce((
    select jsonb_agg(private.song_json(q) order by q.created_at desc, q.id desc)
    from (select s.* from public.songs s
          where s.couple_id = v_couple and private.song_open(s, v_me) and (p_before is null or s.created_at < p_before)
          order by s.created_at desc, s.id desc limit least(greatest(coalesce(p_limit, 100), 1), 200)) q), '[]'::jsonb);
end
$$;

-- As before, without a word to the partner while the letter is closed.
create or replace function public.edit_song(p_id uuid, p_title text default null, p_artist text default null, p_note text default null)
returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_title text := private.song_words(p_title, 80, 'title');
  v_song public.songs;
begin
  select * into v_song from public.songs s where s.id = p_id and s.couple_id = v_couple and private.song_open(s, v_me) for update;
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
  if v_song.letter_id is null then
    perform private.emit(v_couple, v_me, 'songs_changed', 'song', p_id, '{}'::jsonb, true);
  end if;
end
$$;

create or replace function public.delete_song(p_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_song public.songs;
begin
  select * into v_song from public.songs s where s.id = p_id and s.couple_id = v_couple and private.song_open(s, v_me) for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_song.shared_by <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  delete from public.songs s where s.id = p_id;
  if v_song.letter_id is null then
    perform private.emit(v_couple, v_me, 'songs_changed', 'song', p_id, '{}'::jsonb, true);
  end if;
end
$$;

create or replace function public.react_song(p_id uuid, p_reaction text) returns void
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
  select s.shared_by into v_by from public.songs s where s.id = p_id and s.couple_id = v_couple and private.song_open(s, v_me) for update;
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

create or replace function public.keep_moment_song(p_user uuid) returns uuid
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
    and s.letter_id is null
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

-- Putting a song somewhere ------------------------------------------------------------------------------------------------------

-- p_song is a song of Our songs ({"id"}), or a track ({"service", "external_id", "title", "artist"}). A track I have in Our
-- songs already is that song; otherwise it goes in, without news of its own. With p_letter it stays closed with the letter.
create function private.attach_song(p_couple uuid, p_me uuid, p_song jsonb, p_letter uuid default null) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_service text := p_song ->> 'service';
  v_external text := p_song ->> 'external_id';
  v_title text;
  v_id uuid;
begin
  if p_song ? 'id' then
    select s.id into v_id from public.songs s
    where s.id::text = lower(p_song ->> 'id') and s.couple_id = p_couple
      -- the closed song of this very letter may stay; no other closed song may be pointed at
      and (s.letter_id is null or s.letter_id = p_letter);
    if v_id is null then
      raise exception 'FLOVE:NOT_FOUND';
    end if;
    return v_id;
  end if;
  perform private.check_track(v_service, v_external);
  v_title := private.song_words(p_song ->> 'title', 80, 'title');
  if v_title is null and not private.has_track(v_service, v_external) then
    raise exception 'FLOVE:INVALID:title';
  end if;
  perform private.lock_songs(p_me);
  select s.id into v_id from public.songs s
  where s.couple_id = p_couple and s.shared_by = p_me and s.service = v_service and s.external_id = v_external
    and (s.letter_id is null or s.letter_id = p_letter)
  order by s.letter_id nulls first, s.created_at desc limit 1;
  if v_id is not null then
    return v_id;
  end if;
  if (select count(*) from public.songs s where s.shared_by = p_me and s.couple_id = p_couple
        and private.couple_day_at(p_couple, s.created_at) = public.couple_today(p_couple)
        and s.created_at > now() - interval '3 days') >= 50 then
    raise exception 'FLOVE:LIMIT_REACHED:songs';
  end if;
  insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist, letter_id)
  values (p_couple, p_me, v_service, v_external, v_title, private.song_words(p_song ->> 'artist', 80, 'artist'), p_letter)
  returning id into v_id;
  if p_letter is null then
    perform private.emit(p_couple, p_me, 'songs_changed', 'song', v_id, '{}'::jsonb, true);
  end if;
  return v_id;
end
$$;

-- p_song on the four functions below: null leaves the song as it is (also what older APKs send), {} takes it off.
create function private.set_memory_song(p_memory uuid, p_song jsonb) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  if p_song is not null then
    update public.memories m
    set song_id = case when p_song <> '{}'::jsonb then private.attach_song(v_couple, v_me, p_song) end
    where m.id = p_memory and m.couple_id = v_couple;
  end if;
end
$$;

drop function public.create_memory(text, date, text, text, double precision, double precision);
create function public.create_memory(
  p_title text, p_happened_on date default null, p_place_name text default null, p_side_body text default null,
  p_lat double precision default null, p_lng double precision default null, p_song jsonb default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid := private.create_memory(p_title, p_happened_on, p_place_name, p_side_body);
begin
  perform private.set_memory_position(v_id, p_lat, p_lng);
  perform private.set_memory_song(v_id, p_song);
  return v_id;
end
$$;

drop function public.update_memory(uuid, text, date, text, double precision, double precision);
create function public.update_memory(
  p_memory uuid, p_title text, p_happened_on date, p_place_name text,
  p_lat double precision default null, p_lng double precision default null, p_song jsonb default null
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.update_memory(p_memory, p_title, p_happened_on, p_place_name);
  perform private.set_memory_position(p_memory, p_lat, p_lng);
  perform private.set_memory_song(p_memory, p_song);
end
$$;

create or replace function public.list_memories() returns jsonb
language sql stable set search_path = ''
as $$
  select coalesce(jsonb_agg(x.memory || jsonb_build_object('lat', m.lat, 'lng', m.lng, 'song_id', m.song_id) order by x.n), '[]'::jsonb)
  from jsonb_array_elements(private.list_memories()) with ordinality as x(memory, n)
  left join public.memories m on m.id = (x.memory ->> 'id')::uuid
$$;

create function private.set_letter_song(p_letter uuid, p_song jsonb) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_song uuid;
begin
  if p_song is null then
    return;
  end if;
  if p_song <> '{}'::jsonb then
    v_song := private.attach_song(v_couple, v_me, p_song, p_letter);
  end if;
  update public.letter_bodies b set song_id = v_song where b.letter_id = p_letter;
  -- a song that was only for this letter goes with it
  delete from public.songs s where s.letter_id = p_letter and s.id is distinct from v_song;
end
$$;

alter function public.create_letter_draft(text, text, text, timestamptz) set schema private;
create function public.create_letter_draft(
  p_occasion text, p_title text, p_body text, p_open_at timestamptz default null, p_song jsonb default null
) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_id uuid := private.create_letter_draft(p_occasion, p_title, p_body, p_open_at);
begin
  perform private.set_letter_song(v_id, p_song);
  return v_id;
end
$$;

alter function public.update_letter_draft(uuid, text, text, timestamptz, text, boolean) set schema private;
create function public.update_letter_draft(
  p_letter uuid, p_title text, p_body text, p_open_at timestamptz default null, p_photo_path text default null,
  p_clear_photo boolean default false, p_song jsonb default null
) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.update_letter_draft(p_letter, p_title, p_body, p_open_at, p_photo_path, p_clear_photo);
  perform private.set_letter_song(p_letter, p_song);
end
$$;

-- Either of us chooses "Our song"; null takes it off, without a word.
create function public.set_our_song(p_song uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_now uuid;
begin
  select c.our_song_id into v_now from public.couples c where c.id = v_couple for update;
  if v_now is not distinct from p_song then
    return;
  end if;
  if p_song is not null and not exists (
    select 1 from public.songs s where s.id = p_song and s.couple_id = v_couple and s.letter_id is null) then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  update public.couples c set our_song_id = p_song where c.id = v_couple;
  if p_song is null then
    perform private.emit(v_couple, v_me, 'songs_changed', null, null, '{}'::jsonb, true);
  else
    perform private.emit(v_couple, v_me, 'our_song_set', 'song', p_song, '{}'::jsonb);
  end if;
end
$$;
insert into private.push_types (type, title_key, body_key, open_target, with_subject)
values ('our_song_set', 'notif_our_song_set_title', 'notif_our_song_set_body', 'song', true);

-- Search and match, for the Edge Function --------------------------------------------------------------------------------------------

-- YouTube allows 100 searches a day for the whole app; the day ends at midnight in California. Numbers, not who searched.
create table private.music_usage (
  service text not null check (service in ('youtube')),
  day date not null,
  searches int not null,
  primary key (service, day)
);
alter table private.music_usage enable row level security;

-- Answers of a day, by the search text. Whose search it was is not kept.
create table private.music_searches (
  service text not null check (service in ('spotify', 'youtube')),
  query text not null check (char_length(query) between 1 and 120),
  results jsonb not null,
  until timestamptz not null default now() + interval '24 hours',
  primary key (service, query)
);
create index music_searches_until_idx on private.music_searches (until);
alter table private.music_searches enable row level security;

create function public.music_search_cached(p_service text, p_query text) returns jsonb
language sql stable security definer set search_path = ''
as $$ select s.results from private.music_searches s where s.service = p_service and s.query = p_query and s.until > now() $$;

create function public.save_music_search(p_service text, p_query text, p_results jsonb) returns void
language plpgsql security definer set search_path = ''
as $$
begin
  delete from private.music_searches s where s.until <= now();
  insert into private.music_searches as s (service, query, results) values (p_service, p_query, p_results)
  on conflict (service, query) do update set results = excluded.results, until = excluded.until;
end
$$;

-- Takes one of the day's searches. `back_at` says when there are new ones, also while there are some left.
create function public.take_music_search(p_service text) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_day date := (now() at time zone 'America/Los_Angeles')::date;
  v_taken int;
begin
  delete from private.music_usage u where u.day < v_day - 7;
  insert into private.music_usage as u (service, day, searches) values (p_service, v_day, 1)
  on conflict (service, day) do update set searches = u.searches + 1 where u.searches < 100
  returning u.searches into v_taken;
  return jsonb_build_object('ok', v_taken is not null, 'back_at', ((v_day + 1)::timestamp at time zone 'America/Los_Angeles'));
end
$$;

create function public.music_track(p_service text, p_external_id text) returns jsonb
language sql stable security definer set search_path = ''
as $$ select private.track_json(p_service, p_external_id) $$;

-- Null: Spotify doesn't have it. Asked again after 30 days.
create function public.save_music_match(p_youtube_id text, p_spotify_id text, p_sure boolean) returns void
language sql security definer set search_path = ''
as $$
  update public.music_tracks t
  set spotify_id = p_spotify_id, spotify_sure = case when p_spotify_id is not null then coalesce(p_sure, false) end, matched_at = now()
  where t.service = 'youtube' and t.external_id = p_youtube_id
$$;

-- Export (4.12) ------------------------------------------------------------------------------------------------------------------------

alter function private.export_own_extras(uuid) rename to export_own_extras_m21b;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21b(p_couple) || jsonb_build_object(
    'my_songs_on_memories', coalesce((
      select jsonb_agg(jsonb_build_object('memory', m.title, 'song', coalesce(s.own_title, t.title),
        'link', private.song_link(s.service, s.external_id)) order by m.created_at)
      from public.memories m join public.songs s on s.id = m.song_id
      left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where m.couple_id = p_couple and m.created_by = auth.uid()), '[]'::jsonb),
    'my_songs_in_letters', coalesce((
      select jsonb_agg(jsonb_build_object('letter', l.title, 'song', coalesce(s.own_title, t.title),
        'link', private.song_link(s.service, s.external_id)) order by l.created_at)
      from public.letters l join public.letter_bodies b on b.letter_id = l.id join public.songs s on s.id = b.song_id
      left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where l.couple_id = p_couple and l.from_user = auth.uid()), '[]'::jsonb),
    'our_song', (
      select jsonb_build_object('title', coalesce(s.own_title, t.title), 'link', private.song_link(s.service, s.external_id))
      from public.couples c join public.songs s on s.id = c.our_song_id
      left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where c.id = p_couple and exists (select 1 from public.couple_members cm where cm.couple_id = c.id and cm.user_id = auth.uid())))
$$;

-- Test partner: a sealed letter with a song (it waits for "can't sleep"), and "Our song" from what we have.
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21b;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_id uuid;
begin
  if p_action = 'send_song_letter' then
    v_id := public.create_letter_draft('cant_sleep', 'Test partner letter with a song', 'Close your eyes and listen.', null,
      jsonb_build_object('service', 'youtube', 'external_id', 'CvFH_6DNRCY', 'title', 'Clair de lune', 'artist', 'Claude Debussy'));
    perform public.seal_letter(v_id);
    return jsonb_build_object('action', p_action, 'result', 'ok', 'letter_id', v_id);
  end if;
  if p_action = 'set_our_song' then
    select s.id into v_id from public.songs s
    where s.couple_id = v_couple and s.letter_id is null
      and s.id is distinct from (select c.our_song_id from public.couples c where c.id = v_couple)
    order by s.created_at desc limit 1;
    if v_id is null then
      return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
    end if;
    perform public.set_our_song(v_id);
    return jsonb_build_object('action', p_action, 'result', 'ok');
  end if;
  return private.dev_run_action_m21b(p_caller, p_bot, p_action, p_args);
end
$$;

-- Who may call what ----------------------------------------------------------------------------------------------------------------------

revoke execute on function
  public.create_memory(text, date, text, text, double precision, double precision, jsonb),
  public.update_memory(uuid, text, date, text, double precision, double precision, jsonb),
  public.create_letter_draft(text, text, text, timestamptz, jsonb),
  public.update_letter_draft(uuid, text, text, timestamptz, text, boolean, jsonb), public.set_our_song(uuid) from public, anon;
grant execute on function
  public.create_memory(text, date, text, text, double precision, double precision, jsonb),
  public.update_memory(uuid, text, date, text, double precision, double precision, jsonb),
  public.create_letter_draft(text, text, text, timestamptz, jsonb),
  public.update_letter_draft(uuid, text, text, timestamptz, text, boolean, jsonb), public.set_our_song(uuid) to authenticated;
revoke execute on function
  public.music_search_cached(text, text), public.save_music_search(text, text, jsonb), public.take_music_search(text),
  public.music_track(text, text), public.save_music_match(text, text, boolean) from public, anon, authenticated;
grant execute on function
  public.music_search_cached(text, text), public.save_music_search(text, text, jsonb), public.take_music_search(text),
  public.music_track(text, text), public.save_music_match(text, text, boolean) to service_role;
revoke execute on function
  private.song_open(public.songs, uuid), private.open_letter_song(), private.attach_song(uuid, uuid, jsonb, uuid),
  private.set_memory_song(uuid, jsonb), private.set_letter_song(uuid, jsonb),
  private.create_letter_draft(text, text, text, timestamptz),
  private.update_letter_draft(uuid, text, text, timestamptz, text, boolean), private.export_own_extras_m21b(uuid),
  private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;
-- the export runs as the reader and needs it
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;

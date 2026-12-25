-- M21F: the Spotify account (docs/design/14-music.md 7, decisions D-S09, D-375 to D-381).
-- Nobody reads these tables. The phone gets its own switches from `my_music_account`; the Edge Function `music` asks
-- `music_access` whose token it may use for what, so the rules of who sees what are here and nowhere else.

create table private.music_accounts (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  -- the refresh token in Vault; null for the Test partner
  secret_id uuid,
  scopes text[] not null default '{}',
  -- Spotify's 180 days count from here
  connected_at timestamptz not null default now(),
  -- Spotify said no to the token: only signing in again helps
  broken_at timestamptz,
  show_now boolean not null default false,
  show_recent boolean not null default false,
  share_taste boolean not null default false,
  playlist_id text check (playlist_id ~ '^[A-Za-z0-9]{10,40}$'),
  -- what Flove has put there: only this is ever taken out again
  playlist_items text[] not null default '{}',
  playlist_dirty boolean not null default false,
  playlist_claimed_at timestamptz,
  playlist_synced_at timestamptz,
  -- the Test partner's pretended Spotify
  dev_answer jsonb
);
alter table private.music_accounts enable row level security;

-- "Songs you both play", for a day.
create table private.music_common (
  couple_id uuid primary key references public.couples(id) on delete cascade,
  result jsonb not null,
  made_at timestamptz not null default now()
);
alter table private.music_common enable row level security;
revoke all on private.music_accounts, private.music_common from public, anon, authenticated;

create function private.music_partner(p_user uuid) returns uuid
language sql stable security definer set search_path = ''
as $$
  select o.user_id from public.couple_members m
  join public.couples c on c.id = m.couple_id and c.status = 'active'
  join public.couple_members o on o.couple_id = m.couple_id and o.user_id <> m.user_id and o.left_at is null
  where m.user_id = p_user and m.left_at is null
$$;

-- The token goes with the row, however the row goes.
create function private.forget_music_token() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  delete from vault.secrets s where s.id = old.secret_id;
  return null;
end
$$;
create trigger music_accounts_forget_token after delete on private.music_accounts
  for each row when (old.secret_id is not null) execute function private.forget_music_token();

-- What was agreed on with one partner ends with them. The playlist stays in Spotify, Flove just lets go of it.
create function private.music_unpaired() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  update private.music_accounts a
  set show_now = false, share_taste = false, playlist_id = null, playlist_items = '{}', playlist_dirty = false, playlist_synced_at = null
  where a.user_id = new.user_id;
  delete from private.music_common c where c.couple_id = new.couple_id;
  return null;
end
$$;
create trigger couple_members_music_unpaired after update of left_at on public.couple_members
  for each row when (old.left_at is null and new.left_at is not null) execute function private.music_unpaired();

-- For the phone ---------------------------------------------------------------------------------------------------------------------

-- The songs that belong into the playlist: Spotify's own, and sure matches of YouTube Music songs, each once.
create function private.playlist_songs(p_couple uuid) returns table (id text, at timestamptz)
language sql stable security definer set search_path = ''
as $$
  select x.id, min(x.at) from (
    select case s.service when 'spotify' then s.external_id else case when t.spotify_sure then t.spotify_id end end as id, s.created_at as at
    from public.songs s left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
    where s.couple_id = p_couple and s.letter_id is null and s.service in ('spotify', 'youtube')) x
  where x.id is not null group by x.id
$$;

-- `again`: Spotify asks for a new yes after 180 days, so the page asks from day 170.
create function public.my_music_account() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_partner uuid := private.music_partner(v_me);
  v_couple uuid := private.my_couple_id();
  v_mine private.music_accounts;
  v_theirs private.music_accounts;
begin
  select * into v_mine from private.music_accounts a where a.user_id = v_me;
  select * into v_theirs from private.music_accounts a where a.user_id = v_partner and a.broken_at is null;
  return jsonb_build_object(
    'connected', v_mine.user_id is not null,
    'works', v_mine.user_id is not null and v_mine.broken_at is null,
    'again', coalesce(v_mine.broken_at is not null or v_mine.connected_at < now() - interval '170 days', false),
    'scopes', to_jsonb(coalesce(v_mine.scopes, '{}')),
    'show_now', coalesce(v_mine.show_now, false),
    'show_recent', coalesce(v_mine.show_recent, false),
    'share_taste', coalesce(v_mine.share_taste, false),
    'playlist', case when v_mine.playlist_id is not null then jsonb_build_object(
      'id', v_mine.playlist_id, 'songs', cardinality(v_mine.playlist_items),
      'left_out', (select count(distinct (s.service, s.external_id)) from public.songs s
        left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
        where s.couple_id = v_couple and s.letter_id is null and s.service = 'youtube' and not coalesce(t.spotify_sure, false)),
      'waits', v_mine.playlist_dirty or v_mine.playlist_synced_at is null, 'synced_at', v_mine.playlist_synced_at) end,
    'partner_shows_now', coalesce(v_theirs.show_now, false),
    'partner_shares_taste', coalesce(v_theirs.share_taste, false));
end
$$;

-- Null leaves a switch as it is. Only for what Spotify has agreed to.
create function public.set_music_sharing(p_now boolean default null, p_taste boolean default null, p_recent boolean default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_was private.music_accounts;
  v_is private.music_accounts;
begin
  select * into v_was from private.music_accounts a where a.user_id = v_me for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if (coalesce(p_now, false) and not 'user-read-currently-playing' = any(v_was.scopes))
      or (coalesce(p_recent, false) and not 'user-read-recently-played' = any(v_was.scopes))
      or (coalesce(p_taste, false) and not 'user-top-read' = any(v_was.scopes)) then
    raise exception 'FLOVE:INVALID:scope';
  end if;
  update private.music_accounts a
  set show_now = coalesce(p_now, a.show_now), share_taste = coalesce(p_taste, a.share_taste), show_recent = coalesce(p_recent, a.show_recent)
  where a.user_id = v_me returning * into v_is;
  if v_is.share_taste is distinct from v_was.share_taste then
    delete from private.music_common c where c.couple_id = v_couple;
  end if;
  if (v_is.show_now, v_is.share_taste) is distinct from (v_was.show_now, v_was.share_taste) then
    -- the partner's Home looks again: a line that is gone is gone at once
    perform private.emit(v_couple, v_me, 'songs_changed', null, null, '{}'::jsonb, true);
  end if;
  return public.my_music_account();
end
$$;

-- Deletes the token. The playlist stays in Spotify, it is the person's own.
create function public.disconnect_music() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.my_couple_id();
  v_shared boolean;
begin
  delete from private.music_accounts a where a.user_id = v_me returning a.show_now or a.share_taste into v_shared;
  if v_couple is not null and v_shared then
    delete from private.music_common c where c.couple_id = v_couple;
    perform private.emit(v_couple, v_me, 'songs_changed', null, null, '{}'::jsonb, true);
  end if;
end
$$;

-- For the Edge Function (service role only) -----------------------------------------------------------------------------------------------

-- After signing in. The switches stay as they were: "Your choices stay."
create function public.save_music_account(p_user uuid, p_token text, p_scopes text[]) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_secret uuid;
begin
  if coalesce(length(p_token), 0) not between 10 and 2000 then
    raise exception 'FLOVE:INVALID:token';
  end if;
  perform pg_advisory_xact_lock(hashtextextended('music:' || p_user, 0));
  select a.secret_id into v_secret from private.music_accounts a where a.user_id = p_user;
  if v_secret is null then
    v_secret := vault.create_secret(p_token);
  else
    perform vault.update_secret(v_secret, p_token);
  end if;
  insert into private.music_accounts as a (user_id, secret_id, scopes) values (p_user, v_secret, p_scopes)
  on conflict (user_id) do update set secret_id = excluded.secret_id, scopes = excluded.scopes, connected_at = now(), broken_at = null,
    dev_answer = null,
    show_now = a.show_now and 'user-read-currently-playing' = any(excluded.scopes),
    show_recent = a.show_recent and 'user-read-recently-played' = any(excluded.scopes),
    share_taste = a.share_taste and 'user-top-read' = any(excluded.scopes);
end
$$;

create function private.music_token(p_secret uuid) returns text
language sql stable security definer set search_path = ''
as $$ select ds.decrypted_secret from vault.decrypted_secrets ds where ds.id = p_secret $$;

-- Whose Spotify may be asked, for `p_user`: 'now' the partner's, 'mine' and 'recent' their own, 'common' both. Empty: nobody's.
create function public.music_access(p_user uuid, p_need text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  with people as (
    select a.*, a.user_id = p_user as me from private.music_accounts a
    where a.broken_at is null and a.user_id in (p_user, private.music_partner(p_user))),
  allowed as (
    select p.* from people p where case p_need
      when 'now' then not p.me and p.show_now
      when 'mine' then p.me and 'user-read-currently-playing' = any(p.scopes)
      when 'recent' then p.me and p.show_recent
      when 'playlist' then p.me and 'playlist-modify-private' = any(p.scopes)
      when 'common' then p.share_taste and (select count(*) from people o where o.share_taste) = 2
      else false end)
  select coalesce(jsonb_agg(jsonb_build_object('user', a.user_id, 'me', a.me, 'token', private.music_token(a.secret_id), 'dev', a.dev_answer)
    order by a.me desc), '[]'::jsonb) from allowed a
$$;

-- Spotify sometimes answers with a new refresh token, and the old one stops working. Two calls at once must not mix them up:
-- only the one that used the current token may replace it, and only then does a "no" count.
create function public.renew_music_token(p_user uuid, p_old text, p_new text) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_secret uuid;
  v_now text;
begin
  perform pg_advisory_xact_lock(hashtextextended('music:' || p_user, 0));
  select a.secret_id, private.music_token(a.secret_id) into v_secret, v_now from private.music_accounts a where a.user_id = p_user;
  if v_now is null or v_now <> p_old then
    return v_now;
  end if;
  if p_new is null then
    update private.music_accounts a set broken_at = now() where a.user_id = p_user;
    return null;
  end if;
  perform vault.update_secret(v_secret, p_new);
  return p_new;
end
$$;

create function public.music_common_kept(p_user uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select c.result from private.music_common c join public.couple_members m on m.couple_id = c.couple_id and m.left_at is null
  where m.user_id = p_user and c.made_at > now() - interval '1 day' and jsonb_array_length(public.music_access(p_user, 'common')) = 2
$$;

create function public.save_music_common(p_user uuid, p_result jsonb) returns void
language sql security definer set search_path = ''
as $$
  insert into private.music_common as c (couple_id, result)
  select m.couple_id, p_result from public.couple_members m
  -- a switch may have gone off while Spotify was answering
  where m.user_id = p_user and m.left_at is null and jsonb_array_length(public.music_access(p_user, 'common')) = 2
  on conflict (couple_id) do update set result = excluded.result, made_at = now()
$$;

-- What to add to and take out of the playlist now. Asking claims the work, so that two runs don't do it twice.
create function public.music_playlist_plan(p_user uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_account private.music_accounts;
  v_couple uuid;
begin
  select m.couple_id into v_couple from public.couple_members m where m.user_id = p_user and m.left_at is null
    and private.music_partner(p_user) is not null;
  update private.music_accounts a set playlist_dirty = false, playlist_claimed_at = now()
  where a.user_id = p_user and a.playlist_id is not null and a.broken_at is null and v_couple is not null
  returning * into v_account;
  if not found then
    return null;
  end if;
  return jsonb_build_object('playlist_id', v_account.playlist_id,
    'add', coalesce((select jsonb_agg(s.id order by s.at, s.id) from private.playlist_songs(v_couple) s
      where s.id <> all(v_account.playlist_items)), '[]'::jsonb),
    'remove', coalesce((select jsonb_agg(i.id) from unnest(v_account.playlist_items) i(id)
      where i.id not in (select s.id from private.playlist_songs(v_couple) s)), '[]'::jsonb));
end
$$;

-- Step by step: after each hundred songs, so that a run that breaks off doesn't add them again. Null id: the playlist is gone.
create function public.save_music_playlist(p_user uuid, p_playlist text, p_added text[], p_removed text[], p_done boolean) returns void
language sql security definer set search_path = ''
as $$
  update private.music_accounts a
  set playlist_id = p_playlist,
    playlist_items = case when p_playlist is null then '{}'
      else (select coalesce(array_agg(i.id order by i.n), '{}') from unnest(a.playlist_items || p_added) with ordinality i(id, n)
        where i.id <> all(p_removed)) end,
    playlist_dirty = a.playlist_dirty and p_playlist is not null,
    playlist_synced_at = case when p_playlist is null then null when p_done then now() else a.playlist_synced_at end
  where a.user_id = p_user
$$;

-- The playlist follows by itself ------------------------------------------------------------------------------------------------------------

create function private.playlists_wait(p_couple uuid) returns void
language sql security definer set search_path = ''
as $$
  update private.music_accounts a set playlist_dirty = true
  where a.playlist_id is not null and not a.playlist_dirty
    and a.user_id in (select m.user_id from public.couple_members m where m.couple_id = p_couple and m.left_at is null)
$$;

create function private.song_moves_playlists() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.playlists_wait(case when tg_op = 'DELETE' then old.couple_id else new.couple_id end);
  return null;
end
$$;
create trigger songs_move_playlists after insert or delete or update of letter_id on public.songs
  for each row execute function private.song_moves_playlists();

create function private.match_moves_playlists() returns trigger
language plpgsql security definer set search_path = ''
as $$
begin
  perform private.playlists_wait(s.couple_id) from public.songs s where s.service = new.service and s.external_id = new.external_id;
  return null;
end
$$;
create trigger music_tracks_move_playlists after update of spotify_id, spotify_sure on public.music_tracks
  for each row when ((old.spotify_id, old.spotify_sure) is distinct from (new.spotify_id, new.spotify_sure))
  execute function private.match_moves_playlists();

-- Every ten minutes at most per person, and only when something changed or the last run broke off.
create function private.playlists_due() returns setof uuid
language sql stable security definer set search_path = ''
as $$
  select a.user_id from private.music_accounts a
  where a.playlist_id is not null and a.broken_at is null and a.dev_answer is null
    and (a.playlist_dirty or a.playlist_claimed_at > coalesce(a.playlist_synced_at, '-infinity'))
    and (a.playlist_claimed_at is null or a.playlist_claimed_at < now() - interval '9 minutes')
  order by a.playlist_claimed_at nulls first limit 20
$$;

create function private.post_playlists() returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_url text;
  v_secret text;
  v_users jsonb;
begin
  select jsonb_agg(d) into v_users from private.playlists_due() d;
  if v_users is null or not private.music_on('spotify_account') then
    return;
  end if;
  select ds.decrypted_secret into v_url from vault.decrypted_secrets ds where ds.name = 'project_url';
  select ds.decrypted_secret into v_secret from vault.decrypted_secrets ds where ds.name = 'push_hook_secret';
  if v_url is null or v_secret is null then
    return;
  end if;
  perform net.http_post(
    url := v_url || '/functions/v1/music',
    body := jsonb_build_object('action', 'playlist_sync', 'users', v_users),
    headers := jsonb_build_object('Content-Type', 'application/json', 'x-flove-hook', v_secret),
    timeout_milliseconds := 60000
  );
end
$$;
select cron.schedule('music-playlists', '*/10 * * * *', $$select private.post_playlists()$$);

-- Export: the switches, never a token -----------------------------------------------------------------------------------------------------------

alter function private.export_own_extras(uuid) rename to export_own_extras_m21e;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21e(p_couple) || jsonb_build_object('my_spotify_account', (
    select jsonb_build_object('connected_at', a.connected_at, 'permissions', a.scopes, 'shows_what_i_listen_to', a.show_now,
      'recently_played', a.show_recent, 'songs_we_both_play', a.share_taste, 'our_songs_playlist', a.playlist_id is not null)
    from private.music_accounts a where a.user_id = auth.uid() and p_couple = private.my_couple_id()))
$$;

-- Test partner: plays a song or stops (every tap changes it), and shares its top songs. Not part of "Do everything".
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21e;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_song jsonb := jsonb_build_object('service', 'spotify', 'id', '4cOdK2wGLETKBW3PvgPWqT', 'title', 'Never Gonna Give You Up',
    'artist', 'Rick Astley', 'durationMs', 213000);
  v_top jsonb;
begin
  if p_action not in ('spotify_play', 'share_top_songs') then
    return private.dev_run_action_m21e(p_caller, p_bot, p_action, p_args);
  end if;
  insert into private.music_accounts as a (user_id, scopes, dev_answer)
  values (p_bot, '{user-read-currently-playing,user-read-recently-played,user-top-read,playlist-modify-private}', '{}')
  on conflict (user_id) do nothing;
  if p_action = 'spotify_play' then
    update private.music_accounts a set dev_answer = case when a.dev_answer ? 'now' then a.dev_answer - 'now'
      else a.dev_answer || jsonb_build_object('now', v_song || jsonb_build_object('startedAt', extract(epoch from now()) * 1000)) end
    where a.user_id = p_bot;
    perform public.set_music_sharing(p_now => true);
  else
    select jsonb_agg(x.song) into v_top from (
      select jsonb_build_object('service', 'spotify', 'id', s.external_id, 'title', coalesce(t.title, s.own_title, '?'),
        'artist', coalesce(t.artist, s.own_artist), 'cover', case when t.cover_url is not null then jsonb_build_object('url', t.cover_url) end,
        'durationMs', t.duration_ms) as song
      from public.songs s left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
      where s.couple_id = private.my_couple_id() and s.service = 'spotify' and s.letter_id is null
      order by s.created_at desc limit 5) x;
    update private.music_accounts a set dev_answer = a.dev_answer || jsonb_build_object('top', coalesce(v_top, '[]') || v_song)
    where a.user_id = p_bot;
    -- off and on: the old answer of the day goes
    perform public.set_music_sharing(p_taste => false);
    perform public.set_music_sharing(p_taste => true);
  end if;
  return jsonb_build_object('action', p_action, 'result', 'ok');
end
$$;

-- Who may call what ----------------------------------------------------------------------------------------------------------------------------

revoke execute on function public.my_music_account(), public.set_music_sharing(boolean, boolean, boolean), public.disconnect_music() from public, anon;
grant execute on function public.my_music_account(), public.set_music_sharing(boolean, boolean, boolean), public.disconnect_music() to authenticated;
revoke execute on function
  public.save_music_account(uuid, text, text[]), public.music_access(uuid, text), public.renew_music_token(uuid, text, text),
  public.music_common_kept(uuid), public.save_music_common(uuid, jsonb), public.music_playlist_plan(uuid),
  public.save_music_playlist(uuid, text, text[], text[], boolean) from public, anon, authenticated;
grant execute on function
  public.save_music_account(uuid, text, text[]), public.music_access(uuid, text), public.renew_music_token(uuid, text, text),
  public.music_common_kept(uuid), public.save_music_common(uuid, jsonb), public.music_playlist_plan(uuid),
  public.save_music_playlist(uuid, text, text[], text[], boolean) to service_role;
revoke execute on function
  private.music_partner(uuid), private.forget_music_token(), private.music_unpaired(), private.playlist_songs(uuid), private.music_token(uuid),
  private.playlists_wait(uuid), private.song_moves_playlists(), private.match_moves_playlists(), private.playlists_due(), private.post_playlists(),
  private.export_own_extras_m21e(uuid), private.dev_run_action(uuid, uuid, text, jsonb) from public, anon, authenticated;
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;

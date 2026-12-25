-- M21E: Guess the song and Who sent it? (docs/design/14-music.md 6.2, 6.3, decision D-S08, D-367 to D-372).
-- A clip is a round like a hum. The guesser gets title, artist, hint and Spotify's id from no table or list before the
-- guess; `play_clip` alone names the id, because the listener's own Spotify has to play it.

-- Clips --------------------------------------------------------------------------------------------------------------------

alter table public.guess_rounds drop constraint guess_rounds_kind_check;
alter table public.guess_rounds add constraint guess_rounds_kind_check check (kind in ('hum', 'clip'));
alter table public.guess_rounds add column start_ms int check (start_ms between 0 and 3600000);
alter table public.guess_rounds add column clip_ms int check (clip_ms in (5000, 10000, 20000));
alter table public.guess_rounds add column extra_used smallint not null default 0 check (extra_used between 0 and 2);
alter table public.guess_rounds add column plays int not null default 0;
alter table public.guess_rounds add constraint guess_rounds_clip check (kind <> 'clip' or (start_ms is not null and clip_ms is not null));
alter table public.guess_secrets add column spotify_id text check (spotify_id ~ '^[A-Za-z0-9]{22}$');

-- Spotify's titles carry extras nobody says: "(feat. Kaya Lind)", " - Remastered 2011".
create function private.plain_title(p_title text) returns text
language sql immutable set search_path = ''
as $$
  select coalesce(nullif(btrim(regexp_replace(regexp_replace(p_title, '[(\[][^)\]]*[)\]]', ' ', 'g'), '\s+[-–—]\s+.*$', '')), ''), p_title)
$$;

create function private.title_matches(p_title text, p_guess text) returns boolean
language sql immutable set search_path = ''
as $$
  select coalesce(private.title_key(p_guess) in (private.title_key(p_title), private.title_key(private.plain_title(p_title))), false)
$$;

-- The song of Our songs that this Spotify song already is, also as a song of YouTube Music.
create function private.kept_track(p_couple uuid, p_spotify_id text) returns uuid
language sql stable security definer set search_path = ''
as $$
  select s.id from public.songs s
  left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id
  where s.couple_id = p_couple and s.letter_id is null
    and ((s.service = 'spotify' and s.external_id = p_spotify_id) or (s.service = 'youtube' and t.spotify_id = p_spotify_id and t.spotify_sure))
  order by s.created_at limit 1
$$;

-- A song as the games show it: its name (own words first), its cover, and what Spotify has to play.
create function private.song_card(p_service text, p_external_id text, p_title text, p_artist text) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('service', p_service, 'external_id', p_external_id, 'title', coalesce(p_title, t.title),
    'artist', coalesce(p_artist, t.artist), 'cover_url', t.cover_url, 'cover_w', t.cover_w, 'cover_h', t.cover_h,
    'spotify_id', case when p_service = 'spotify' then p_external_id when t.spotify_sure then t.spotify_id end)
  from (select 1) one left join public.music_tracks t on t.service = p_service and t.external_id = p_external_id
$$;

-- As before, with the song of a clip once it is known. `saved` too: before the guess it would say that it is in our list.
create or replace function private.round_json(p_round public.guess_rounds, p_reader uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_round) - 'couple_id' - 'path' || jsonb_build_object(
    'path', case when p_round.audio_deleted_at is null then p_round.path end,
    'saved', case when p_round.kind = 'hum' then exists (select 1 from public.songs s where s.round_id = p_round.id)
                  else k.known and private.kept_track(p_round.couple_id, x.spotify_id) is not null end,
    'has_hint', x.hint is not null,
    'hint', case when k.known or p_round.hint_opened_at is not null then x.hint end,
    'title', case when k.known then x.title end,
    'artist', case when k.known then x.artist end,
    'card', case when k.known and x.spotify_id is not null then private.song_card('spotify', x.spotify_id, x.title, x.artist) end)
  from public.guess_secrets x, (select p_reader = p_round.sender or p_round.status in ('guessed', 'done') as known) k
  where x.round_id = p_round.id
$$;

-- As before, with whether my partner's Spotify can start songs: only then a clip makes sense.
create or replace function public.round_list() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  return jsonb_build_object('week', private.hum_week(v_couple, v_me),
    'partner_can_play', coalesce((select m.can_play from public.music_people m where m.user_id = private.partner_id(v_couple)), false),
    'rounds', coalesce((
      select jsonb_agg(private.round_json(r, v_me) order by r.sent_at desc)
      from (select g.* from public.guess_rounds g where g.couple_id = v_couple and g.status <> 'draft'
            order by g.sent_at desc limit 200) r), '[]'::jsonb));
end
$$;

-- One call, because nothing has to be uploaded. The phone chooses the id: the same clip twice is one round.
create function public.send_clip(
  p_id uuid, p_spotify_id text, p_title text, p_start_ms int, p_clip_ms int, p_artist text default null, p_hint text default null
) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_title text := private.song_words(p_title, 80, 'title');
  v_artist text := private.song_words(p_artist, 80, 'artist');
  v_hint text := private.song_words(p_hint, 80, 'hint');
begin
  if p_id is null then
    raise exception 'FLOVE:INVALID:id';
  end if;
  perform private.check_track('spotify', p_spotify_id);
  if v_title is null then
    raise exception 'FLOVE:INVALID:title';
  end if;
  if p_start_ms is null or p_start_ms not between 0 and 3600000 then
    raise exception 'FLOVE:INVALID:start';
  end if;
  if p_clip_ms is null or p_clip_ms not in (5000, 10000, 20000) then
    raise exception 'FLOVE:INVALID:length';
  end if;
  perform private.lock_songs(v_me);
  if exists (select 1 from public.guess_rounds r where r.id = p_id) then
    if exists (select 1 from public.guess_rounds r where r.id = p_id and r.sender = v_me and r.couple_id = v_couple) then
      return;
    end if;
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- against mistakes, like Our songs
  if (select count(*) from public.guess_rounds r where r.sender = v_me and r.kind = 'clip' and r.created_at > now() - interval '1 day') >= 50 then
    raise exception 'FLOVE:LIMIT_REACHED:clips';
  end if;
  insert into public.guess_rounds (id, couple_id, kind, sender, guesser, status, start_ms, clip_ms, sent_at)
  values (p_id, v_couple, 'clip', v_me, private.partner_id(v_couple), 'sent', p_start_ms, p_clip_ms, now());
  insert into public.guess_secrets (round_id, title, artist, hint, spotify_id) values (p_id, v_title, v_artist, v_hint, p_spotify_id);
  perform private.note_activity(v_couple, private.couple_day_at(v_couple, now()), v_me, 'game');
  perform private.emit(v_couple, v_me, 'round_sent', 'guess', p_id, '{"kind": "clip"}'::jsonb);
end
$$;

-- What Spotify needs for one play, and nothing that names the song. The guesser's plays are counted.
create function public.play_clip(p_id uuid) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_round public.guess_rounds := private.my_round(p_id, private.require_couple());
begin
  if v_round.kind <> 'clip' then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_round.guesser = v_me and v_round.status = 'sent' then
    update public.guess_rounds r set plays = r.plays + 1 where r.id = p_id;
  end if;
  return (select jsonb_build_object('spotify_id', x.spotify_id, 'start_ms', v_round.start_ms, 'clip_ms', v_round.clip_ms + 5000 * v_round.extra_used)
          from public.guess_secrets x where x.round_id = p_id);
end
$$;

-- "5 more seconds", twice at most; the sender sees it. Answers with how often it was used.
create function public.more_seconds(p_id uuid) returns int
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_round public.guess_rounds := private.my_round(p_id, private.require_couple());
begin
  if v_round.kind <> 'clip' then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_round.guesser <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if v_round.status <> 'sent' then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if v_round.extra_used >= 2 then
    raise exception 'FLOVE:LIMIT_REACHED:seconds';
  end if;
  update public.guess_rounds r set extra_used = r.extra_used + 1 where r.id = p_id;
  return v_round.extra_used + 1;
end
$$;

-- As before, with the extras of a title left out of the comparison.
create or replace function public.guess_round(p_id uuid, p_guess text default null) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_round public.guess_rounds := private.my_round(p_id, v_couple);
  v_guess text := private.song_words(p_guess, 80, 'guess');
  v_right boolean;
begin
  if v_round.guesser <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if v_round.status <> 'sent' then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if p_guess is not null and v_guess is null then
    raise exception 'FLOVE:INVALID:guess';
  end if;
  select private.title_matches(x.title, v_guess) into v_right from public.guess_secrets x where x.round_id = p_id;
  v_right := coalesce(v_right, false);
  update public.guess_rounds r
  set guess = v_guess, gave_up = v_guess is null, guessed_at = now(), verdict = case when v_right then 'yes' end,
      status = case when v_right or v_guess is null then 'done' else 'guessed' end
  where r.id = p_id returning * into v_round;
  perform private.note_activity(v_couple, private.couple_day_at(v_couple, now()), v_me, 'game');
  -- what was guessed is not in the payload; only how it went
  perform private.emit(v_couple, v_me, 'round_guessed', 'guess', p_id, jsonb_build_object('kind', v_round.kind)
    || case when v_right then '{"verdict": "yes"}'::jsonb when v_guess is null then '{"verdict": "gave_up"}'::jsonb else '{}'::jsonb end);
  return private.round_json(v_round, v_me);
end
$$;

-- As before for a hum. A clip puts the real song into Our songs, or answers with the one that is there.
create or replace function public.save_round(p_id uuid) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_round public.guess_rounds := private.my_round(p_id, v_couple);
  v_secret public.guess_secrets;
  v_song uuid;
begin
  if v_round.status not in ('guessed', 'done') then
    raise exception 'FLOVE:CONFLICT';
  end if;
  select * into v_secret from public.guess_secrets x where x.round_id = p_id;
  if v_round.kind = 'clip' then
    v_song := private.kept_track(v_couple, v_secret.spotify_id);
  else
    select s.id into v_song from public.songs s where s.round_id = p_id;
  end if;
  if v_song is not null then
    return v_song;
  end if;
  if v_round.kind = 'clip' then
    insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist)
    values (v_couple, v_round.sender, 'spotify', v_secret.spotify_id, v_secret.title, v_secret.artist) returning id into v_song;
  else
    insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist, round_id)
    values (v_couple, v_round.sender, 'hum', p_id::text, v_secret.title, v_secret.artist, p_id) returning id into v_song;
  end if;
  perform private.emit(v_couple, v_me, 'songs_changed', 'song', v_song, '{}'::jsonb, true);
  return v_song;
end
$$;

-- Who sent it? -----------------------------------------------------------------------------------------------------------------

create table public.who_rounds (
  id uuid primary key default gen_random_uuid(),
  couple_id uuid not null references public.couples(id) on delete cascade,
  started_by uuid not null references public.profiles(id) on delete cascade,
  song_ids uuid[] not null check (cardinality(song_ids) = 5),
  -- three months per song, by its id; both of us choose from the same
  months jsonb not null,
  created_at timestamptz not null default now()
);
create index who_rounds_couple_idx on public.who_rounds (couple_id, created_at desc);
create table public.who_answers (
  round_id uuid not null references public.who_rounds(id) on delete cascade,
  user_id uuid not null references public.profiles(id) on delete cascade,
  -- {song id: {"who": user id, "month": "2026-09-01"}}
  answers jsonb not null,
  created_at timestamptz not null default now(),
  primary key (round_id, user_id)
);

create function private.answered_who(p_round uuid, p_user uuid) returns boolean
language sql stable security definer set search_path = ''
as $$ select exists (select 1 from public.who_answers w where w.round_id = p_round and w.user_id = p_user) $$;
revoke execute on function private.answered_who(uuid, uuid) from public, anon;
grant execute on function private.answered_who(uuid, uuid) to authenticated;

alter table public.who_rounds enable row level security;
alter table public.who_answers enable row level security;
revoke all on public.who_rounds, public.who_answers from anon, authenticated;
grant select on public.who_rounds, public.who_answers to authenticated;
create policy who_rounds_read on public.who_rounds for select to authenticated using (couple_id = (select private.my_couple_id()));
-- my own always, my partner's only after mine
create policy who_answers_read on public.who_answers for select to authenticated
  using (exists (select 1 from public.who_rounds r where r.id = round_id and r.couple_id = (select private.my_couple_id()))
    and (user_id = (select auth.uid()) or private.answered_who(round_id, (select auth.uid()))));

create function private.song_month(p_couple uuid, p_at timestamptz) returns date
language sql stable security definer set search_path = ''
as $$ select date_trunc('month', p_at at time zone c.timezone)::date from public.couples c where c.id = p_couple $$;

-- What can be asked about: real songs of both, never a hum (one hears who it is) and never one in a closed letter.
create function private.who_songs(p_couple uuid) returns setof public.songs
language sql stable security definer set search_path = ''
as $$ select s.* from public.songs s where s.couple_id = p_couple and s.service <> 'hum' and s.letter_id is null $$;

-- The month of the song and two others of our list; a young list borrows the months before it.
create function private.who_months(p_couple uuid, p_month date) returns jsonb
language sql volatile security definer set search_path = ''
as $$
  select jsonb_agg(m.month order by m.month) from (
    select p_month as month
    union all
    (select c.month from (
      select x.month, 0 as rank, random() as dice
      from (select distinct private.song_month(p_couple, s.created_at) as month from private.who_songs(p_couple) s) x where x.month <> p_month
      union all
      select (p_month - make_interval(months => g.n))::date, g.n, 0 from generate_series(1, 4) g(n)
      where not exists (select 1 from private.who_songs(p_couple) s
        where private.song_month(p_couple, s.created_at) = (p_month - make_interval(months => g.n))::date)) c
     order by c.rank, c.dice limit 2)) m
$$;

create function private.who_json(p_round public.who_rounds, p_reader uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('id', p_round.id, 'started_by', p_round.started_by, 'created_at', p_round.created_at,
    'questions', q.list,
    'answered', coalesce((select jsonb_agg(w.user_id order by w.created_at) from public.who_answers w where w.round_id = p_round.id), '[]'::jsonb),
    'answers', coalesce((select jsonb_object_agg(w.user_id, w.answers) from public.who_answers w
      where w.round_id = p_round.id and (w.user_id = p_reader or private.answered_who(p_round.id, p_reader))), '{}'::jsonb))
  -- a song that somebody deleted since is left out, for both of us
  from (select jsonb_agg(jsonb_build_object('song_id', s.id, 'shared_by', s.shared_by, 'note', s.note,
      'card', private.song_card(s.service, s.external_id, s.own_title, s.own_artist), 'month', private.song_month(p_round.couple_id, s.created_at),
      'months', p_round.months -> s.id::text) order by array_position(p_round.song_ids, s.id)) as list
    from public.songs s where s.id = any(p_round.song_ids) and s.letter_id is null) q
$$;

create function public.who_list() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  return jsonb_build_object('songs', (select count(*) from private.who_songs(v_couple)), 'needed', 12, 'rounds', coalesce((
    select jsonb_agg(private.who_json(r, v_me) order by r.created_at desc)
    from (select w.* from public.who_rounds w where w.couple_id = v_couple
            and exists (select 1 from public.songs s where s.id = any(w.song_ids) and s.letter_id is null)
          order by w.created_at desc limit 20) r), '[]'::jsonb));
end
$$;

-- Draws five songs for both of us. A round that still waits for me comes first, so a second tap starts no second round.
create function public.start_who_round() returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_id uuid;
begin
  perform pg_advisory_xact_lock(hashtextextended('who:' || v_couple::text, 0));
  select r.id into v_id from public.who_rounds r
  where r.couple_id = v_couple and not private.answered_who(r.id, v_me)
    and exists (select 1 from public.songs s where s.id = any(r.song_ids) and s.letter_id is null)
  order by r.created_at limit 1;
  if v_id is not null then
    return v_id;
  end if;
  if (select count(*) from private.who_songs(v_couple)) < 12 then
    raise exception 'FLOVE:NOT_ENOUGH:songs';
  end if;
  -- rounds my partner has not played yet; more would only pile up
  if (select count(*) from public.who_rounds r where r.couple_id = v_couple
        and not private.answered_who(r.id, private.partner_id(v_couple))) >= 3 then
    raise exception 'FLOVE:LIMIT_REACHED:who';
  end if;
  with drawn as (
    select s.id, s.created_at from private.who_songs(v_couple) s order by random() limit 5
  )
  insert into public.who_rounds (couple_id, started_by, song_ids, months)
  select v_couple, v_me, array_agg(d.id), jsonb_object_agg(d.id, private.who_months(v_couple, private.song_month(v_couple, d.created_at)))
  from drawn d returning id into v_id;
  perform private.emit(v_couple, v_me, 'who_started', 'who', v_id, '{}'::jsonb);
  return v_id;
end
$$;

-- All five at once, one time. Answers with the round, and with my partner's answers if they are there.
create function public.answer_who_round(p_id uuid, p_answers jsonb) returns jsonb
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_partner uuid := private.partner_id(v_couple);
  v_round public.who_rounds;
  v_key text;
  v_answer jsonb;
begin
  select * into v_round from public.who_rounds r where r.id = p_id and r.couple_id = v_couple for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if private.answered_who(p_id, v_me) then
    raise exception 'FLOVE:CONFLICT';
  end if;
  if p_answers is null or jsonb_typeof(p_answers) <> 'object' or p_answers = '{}'::jsonb then
    raise exception 'FLOVE:INVALID:answers';
  end if;
  for v_key, v_answer in select e.key, e.value from jsonb_each(p_answers) e loop
    -- only what was asked, and nothing else in it
    if not coalesce(v_round.months ? v_key and jsonb_typeof(v_answer) = 'object'
        and v_answer - 'who' - 'month' = '{}'::jsonb
        and v_answer ->> 'who' in (v_me::text, v_partner::text) and v_round.months -> v_key ? (v_answer ->> 'month'), false) then
      raise exception 'FLOVE:INVALID:answers';
    end if;
  end loop;
  insert into public.who_answers (round_id, user_id, answers) values (p_id, v_me, p_answers);
  perform private.note_activity(v_couple, private.couple_day_at(v_couple, now()), v_me, 'game');
  -- news only for somebody who can see it
  if private.answered_who(p_id, v_partner) then
    perform private.emit(v_couple, v_me, 'who_answered', 'who', p_id, '{}'::jsonb);
  end if;
  return private.who_json(v_round, v_me);
end
$$;

-- Push. The texts of a clip follow its kind (`notif_round_sent_clip_title`), so `enqueue_push` stays as it is.
alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check check (open_target in (
  'home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter', 'event', 'round', 'checkin',
  'dates', 'location', 'map', 'song', 'songs', 'guess', 'who'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('who_started', 'notif_who_started_title', 'notif_who_started_body', 'who', true),
  ('who_answered', 'notif_who_answered_title', 'notif_who_answered_body', 'who', true);

-- Export: the clips I picked and my own answers.
alter function private.export_own_extras(uuid) rename to export_own_extras_m21d;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21d(p_couple) || jsonb_build_object(
    'my_song_clips', coalesce((
      select jsonb_agg(jsonb_build_object('title', x.title, 'artist', x.artist, 'hint', x.hint, 'from_second', r.start_ms / 1000,
        'seconds', r.clip_ms / 1000, 'at', r.sent_at, 'how_it_went', r.verdict) order by r.sent_at)
      from public.guess_rounds r join public.guess_secrets x on x.round_id = r.id
      where r.couple_id = p_couple and r.sender = auth.uid() and r.kind = 'clip'), '[]'::jsonb),
    'my_who_sent_it', coalesce((
      select jsonb_agg(jsonb_build_object('at', w.created_at, 'answers', (
        select jsonb_agg(jsonb_build_object('song', coalesce(s.own_title, t.title), 'my_answer', case when a.value ->> 'who' = auth.uid()::text
          then 'me' else 'my partner' end, 'month', a.value ->> 'month'))
        from jsonb_each(w.answers) a join public.songs s on s.id::text = a.key
        left join public.music_tracks t on t.service = s.service and t.external_id = s.external_id)) order by w.created_at)
      from public.who_answers w join public.who_rounds r on r.id = w.round_id
      where r.couple_id = p_couple and w.user_id = auth.uid()), '[]'::jsonb))
$$;

-- Test partner: a clip, and Who sent it?. "Guess my hum" guesses whatever round waits.
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21d;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_id uuid;
begin
  case p_action
    when 'send_clip' then
      perform public.send_clip(gen_random_uuid(), '4cOdK2wGLETKBW3PvgPWqT', 'Never Gonna Give You Up', 43000, 10000, 'Rick Astley',
        'Everybody has clicked on it once.');
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'play_who' then
      if exists (select 1 from public.who_rounds r where r.couple_id = v_couple and not private.answered_who(r.id, p_bot))
          or (select count(*) from private.who_songs(v_couple)) >= 12 then
        v_id := public.start_who_round();
      else
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      -- right about who for all but the last song, and always the first month
      perform public.answer_who_round(v_id, (
        select jsonb_object_agg(s.id, jsonb_build_object('month', r.months -> s.id::text ->> 0,
          'who', case when s.id = r.song_ids[5] and s.shared_by = p_bot then p_caller when s.id = r.song_ids[5] then p_bot else s.shared_by end))
        from public.who_rounds r join public.songs s on s.id = any(r.song_ids) where r.id = v_id));
      return jsonb_build_object('action', p_action, 'result', 'ok');

    else
      return private.dev_run_action_m21d(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_m21d;
create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language sql set search_path = ''
as $$
  select private.dev_pending_actions_m21d(p_caller, p_bot)
    || case when exists (select 1 from public.who_rounds r join public.couple_members m on m.couple_id = r.couple_id and m.left_at is null
         where m.user_id = p_bot and not private.answered_who(r.id, p_bot)) then array['play_who'] else '{}' end
$$;

-- Who may call what --------------------------------------------------------------------------------------------------------------

revoke execute on function
  public.send_clip(uuid, text, text, int, int, text, text), public.play_clip(uuid), public.more_seconds(uuid),
  public.who_list(), public.start_who_round(), public.answer_who_round(uuid, jsonb) from public, anon;
grant execute on function
  public.send_clip(uuid, text, text, int, int, text, text), public.play_clip(uuid), public.more_seconds(uuid),
  public.who_list(), public.start_who_round(), public.answer_who_round(uuid, jsonb) to authenticated;
revoke execute on function
  private.plain_title(text), private.title_matches(text, text), private.kept_track(uuid, text), private.song_card(text, text, text, text),
  private.song_month(uuid, timestamptz),
  private.who_songs(uuid), private.who_months(uuid, date), private.who_json(public.who_rounds, uuid),
  private.export_own_extras_m21d(uuid), private.dev_run_action(uuid, uuid, text, jsonb), private.dev_pending_actions(uuid, uuid)
  from public, anon, authenticated;
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;

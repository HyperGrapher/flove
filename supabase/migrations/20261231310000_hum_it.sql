-- M21D: Hum it (docs/design/14-music.md 6.1, 6.3, 6.4, decisions D-S07, D-S08, D-360 to D-363).
-- The guesser learns title, artist and hint from no table, payload, error or list before the guess.

-- Tables ----------------------------------------------------------------------------------------------------------------

create table public.guess_rounds (
  id uuid primary key,
  couple_id uuid not null references public.couples(id) on delete cascade,
  kind text not null check (kind in ('hum')),
  sender uuid not null references public.profiles(id) on delete cascade,
  guesser uuid not null references public.profiles(id) on delete cascade,
  status text not null default 'draft' check (status in ('draft', 'sent', 'guessed', 'done')),
  path text,
  duration_ms int check (duration_ms between 500 and 10500),
  -- the drawing of the sound, 0 to 100
  peaks smallint[] check (cardinality(peaks) <= 40 and 0 <= all(peaks) and 100 >= all(peaks)),
  hint_opened_at timestamptz,
  guess text check (char_length(guess) between 1 and 80),
  gave_up boolean not null default false,
  guessed_at timestamptz,
  verdict text check (verdict in ('yes', 'close', 'no')),
  judged_at timestamptz,
  audio_deleted_at timestamptz,
  created_at timestamptz not null default now(),
  sent_at timestamptz,
  constraint guess_rounds_not_to_self check (sender <> guesser),
  constraint guess_rounds_hum check (kind <> 'hum' or (path is not null and duration_ms is not null and peaks is not null))
);
create index guess_rounds_couple_idx on public.guess_rounds (couple_id, sent_at desc);
create index guess_rounds_audio_idx on public.guess_rounds (coalesce(judged_at, guessed_at)) where status = 'done' and audio_deleted_at is null;

-- Its own table, like letter_bodies: the row of a round is readable, this one only after the guess.
create table public.guess_secrets (
  round_id uuid primary key references public.guess_rounds(id) on delete cascade,
  title text not null check (char_length(title) between 1 and 80),
  artist text check (char_length(artist) between 1 and 80),
  hint text check (char_length(hint) between 1 and 80)
);

-- Hums sent per week. A number of its own, so that deleting an old hum gives none back.
create table private.hum_weeks (
  user_id uuid primary key references public.profiles(id) on delete cascade,
  monday date not null,
  sent int not null
);
alter table private.hum_weeks enable row level security;

alter table public.guess_rounds enable row level security;
alter table public.guess_secrets enable row level security;
revoke all on public.guess_rounds, public.guess_secrets from anon, authenticated;
grant select on public.guess_rounds, public.guess_secrets to authenticated;
create policy guess_rounds_read on public.guess_rounds for select to authenticated
  using (couple_id = (select private.my_couple_id()) and (sender = (select auth.uid()) or status <> 'draft'));
create policy guess_secrets_read on public.guess_secrets for select to authenticated
  using (exists (select 1 from public.guess_rounds r where r.id = round_id and r.couple_id = (select private.my_couple_id())
    and (r.sender = (select auth.uid()) or r.status in ('guessed', 'done'))));

-- A kept hum is a song of Our songs. When its sound is deleted, the song stays as a title.
alter table public.songs drop constraint songs_service_check;
alter table public.songs add constraint songs_service_check check (service in ('spotify', 'youtube', 'hum'));
alter table public.songs add column round_id uuid references public.guess_rounds(id) on delete set null;
alter table public.songs add constraint songs_hum_has_title check (service <> 'hum' or own_title is not null);
create unique index songs_round_idx on public.songs (round_id) where round_id is not null;

-- Recordings (6.4) --------------------------------------------------------------------------------------------------------

insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('couple-audio', 'couple-audio', false, 1048576, array['audio/mp4'])
on conflict (id) do nothing;

create function private.hum_path(p_couple uuid, p_round uuid) returns text
language sql immutable set search_path = ''
as $$ select p_couple::text || '/hums/' || p_round::text || '.m4a' $$;

-- Whose recording this may be: the hummer's, or the tester's who hums for their Test partner.
create function private.hums_for(p_user uuid, p_sender uuid) returns boolean
language sql stable security definer set search_path = ''
as $$ select p_user = p_sender or exists (select 1 from private.dev_bots b where b.bot_id = p_sender and b.owner_id = p_user) $$;

create function private.can_upload_hum(p_name text) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.guess_rounds r
    where r.path = p_name and r.status = 'draft' and r.couple_id = private.my_couple_id() and private.hums_for(auth.uid(), r.sender))
$$;
create function private.can_hear_hum(p_name text) returns boolean
language sql stable security definer set search_path = ''
as $$
  select exists (select 1 from public.guess_rounds r
    where r.path = p_name and r.status <> 'draft' and r.audio_deleted_at is null and r.couple_id = private.my_couple_id())
$$;
revoke execute on function private.can_upload_hum(text), private.can_hear_hum(text) from public, anon;
grant execute on function private.can_upload_hum(text), private.can_hear_hum(text) to authenticated;

create policy couple_audio_insert_hummer on storage.objects for insert to authenticated
  with check (bucket_id = 'couple-audio' and (select private.can_upload_hum(name)));
-- the hummer keeps sight of the own file, or the storage API could not delete it after the round is gone
create policy couple_audio_select on storage.objects for select to authenticated
  using (bucket_id = 'couple-audio' and (
    (owner_id = (select auth.uid())::text and (storage.foldername(name))[1] = (select private.my_couple_id())::text)
    or (select private.can_hear_hum(name))));
create policy couple_audio_delete_hummer on storage.objects for delete to authenticated
  using (bucket_id = 'couple-audio' and owner_id = (select auth.uid())::text);

-- Checks ----------------------------------------------------------------------------------------------------------------------

create function private.hum_week_limit() returns int language sql immutable set search_path = '' as $$ select 3 $$;

create function private.hum_week(p_couple uuid, p_user uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select jsonb_build_object('used', coalesce((select w.sent from private.hum_weeks w where w.user_id = p_user and w.monday = d.monday), 0),
    'limit', case when not public.is_premium(p_couple) then private.hum_week_limit() end, 'next_monday', d.monday + 7)
  from (select date_trunc('week', public.couple_today(p_couple))::date as monday) d
$$;

-- What two titles are compared by: letters and digits only, lower case, without accents and a leading article.
create function private.title_key(p_title text) returns text
language sql immutable set search_path = ''
as $$
  select coalesce(nullif(regexp_replace(regexp_replace(k.plain, '^\s*(the|der|die|das)\s+', ''), '[\s[:punct:]’‘“”„´`…–—]', '', 'g'), ''), btrim(lower(p_title)))
  from (select replace(regexp_replace(normalize(lower(p_title), nfd), '[\u0300-\u036f]', '', 'g'), 'ß', 'ss') as plain) k
$$;

-- What the app reads ------------------------------------------------------------------------------------------------------------

-- One round as p_reader may see it.
create function private.round_json(p_round public.guess_rounds, p_reader uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_round) - 'couple_id' - 'path' || jsonb_build_object(
    'path', case when p_round.audio_deleted_at is null then p_round.path end,
    'saved', exists (select 1 from public.songs s where s.round_id = p_round.id),
    'has_hint', x.hint is not null,
    'hint', case when k.known or p_round.hint_opened_at is not null then x.hint end,
    'title', case when k.known then x.title end,
    'artist', case when k.known then x.artist end)
  from public.guess_secrets x, (select p_reader = p_round.sender or p_round.status in ('guessed', 'done') as known) k
  where x.round_id = p_round.id
$$;

create function public.round_list() returns jsonb
language plpgsql stable security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
begin
  return jsonb_build_object('week', private.hum_week(v_couple, v_me), 'rounds', coalesce((
    select jsonb_agg(private.round_json(r, v_me) order by r.sent_at desc)
    from (select g.* from public.guess_rounds g where g.couple_id = v_couple and g.status <> 'draft'
          order by g.sent_at desc limit 200) r), '[]'::jsonb));
end
$$;

create or replace function private.song_json(p_song public.songs) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select to_jsonb(p_song) - 'couple_id' || jsonb_build_object(
    'track', private.track_json(p_song.service, p_song.external_id),
    'hum', (select jsonb_build_object('path', r.path, 'duration_ms', r.duration_ms, 'peaks', r.peaks)
            from public.guess_rounds r where r.id = p_song.round_id and r.kind = 'hum' and r.audio_deleted_at is null),
    'reactions', coalesce((
      select jsonb_agg(jsonb_build_object('user_id', r.user_id, 'reaction', r.reaction, 'created_at', r.created_at) order by r.created_at)
      from public.song_reactions r where r.song_id = p_song.id), '[]'::jsonb))
$$;

-- A round ----------------------------------------------------------------------------------------------------------------------------

create function private.my_round(p_id uuid, p_couple uuid) returns public.guess_rounds
language plpgsql security definer set search_path = ''
as $$
declare
  v_round public.guess_rounds;
begin
  select * into v_round from public.guess_rounds r where r.id = p_id and r.couple_id = p_couple and r.status <> 'draft' for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  return v_round;
end
$$;

-- The phone chooses the id, so an upload that is tried again goes on with the same draft. Answers with the path of the recording.
create function public.create_round(
  p_id uuid, p_title text, p_artist text default null, p_hint text default null, p_duration_ms int default null,
  p_peaks smallint[] default null, p_kind text default 'hum'
) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_title text := private.song_words(p_title, 80, 'title');
  v_artist text := private.song_words(p_artist, 80, 'artist');
  v_hint text := private.song_words(p_hint, 80, 'hint');
  v_round public.guess_rounds;
begin
  if v_title is null then
    raise exception 'FLOVE:INVALID:title';
  end if;
  if p_id is null or p_kind is distinct from 'hum' then
    raise exception 'FLOVE:INVALID:kind';
  end if;
  if p_duration_ms is null or p_duration_ms not between 500 and 10500 then
    raise exception 'FLOVE:INVALID:duration';
  end if;
  if p_peaks is null or cardinality(p_peaks) not between 1 and 40 or 0 > any(p_peaks) or 100 < any(p_peaks) then
    raise exception 'FLOVE:INVALID:peaks';
  end if;
  select * into v_round from public.guess_rounds r where r.id = p_id for update;
  if found then
    if v_round.sender <> v_me or v_round.couple_id <> v_couple then
      raise exception 'FLOVE:NOT_FOUND';
    end if;
    return v_round.path;
  end if;
  insert into public.guess_rounds (id, couple_id, kind, sender, guesser, path, duration_ms, peaks)
  values (p_id, v_couple, 'hum', v_me, private.partner_id(v_couple), private.hum_path(v_couple, p_id), p_duration_ms, p_peaks);
  insert into public.guess_secrets (round_id, title, artist, hint) values (p_id, v_title, v_artist, v_hint);
  return private.hum_path(v_couple, p_id);
end
$$;

create function public.send_round(p_id uuid) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_monday date := date_trunc('week', public.couple_today(v_couple))::date;
  v_round public.guess_rounds;
  v_sent int;
begin
  select * into v_round from public.guess_rounds r where r.id = p_id and r.couple_id = v_couple and r.sender = v_me for update;
  if not found then
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  if v_round.status <> 'draft' then
    return;
  end if;
  if not exists (
    select 1 from storage.objects o where o.bucket_id = 'couple-audio' and o.name = v_round.path
      and private.hums_for(o.owner_id::uuid, v_me) and o.metadata ->> 'mimetype' = 'audio/mp4'
      and (o.metadata ->> 'size')::bigint between 1 and 1048576) then
    raise exception 'FLOVE:INVALID:recording';
  end if;
  insert into private.hum_weeks as w (user_id, monday, sent) values (v_me, v_monday, 1)
  on conflict (user_id) do update set monday = excluded.monday, sent = case when w.monday = excluded.monday then w.sent + 1 else 1 end
  returning sent into v_sent;
  if v_sent > private.hum_week_limit() and not public.is_premium(v_couple) then
    raise exception 'FLOVE:LIMIT_REACHED:hums';
  end if;
  update public.guess_rounds r set status = 'sent', sent_at = now() where r.id = p_id;
  perform private.note_activity(v_couple, private.couple_day_at(v_couple, now()), v_me, 'game');
  perform private.emit(v_couple, v_me, 'round_sent', 'guess', p_id, jsonb_build_object('kind', v_round.kind));
end
$$;

create function public.open_hint(p_id uuid) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_round public.guess_rounds := private.my_round(p_id, private.require_couple());
  v_hint text;
begin
  if v_round.guesser <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  select x.hint into v_hint from public.guess_secrets x where x.round_id = p_id;
  if v_hint is not null and v_round.status = 'sent' then
    update public.guess_rounds r set hint_opened_at = coalesce(r.hint_opened_at, now()) where r.id = p_id;
  end if;
  return v_hint;
end
$$;

-- One guess; null is "I have no idea". The answer is the round with its title.
create function public.guess_round(p_id uuid, p_guess text default null) returns jsonb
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
  select private.title_key(x.title) = private.title_key(v_guess) into v_right from public.guess_secrets x where x.round_id = p_id;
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

create function public.judge_round(p_id uuid, p_verdict text) returns void
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_round public.guess_rounds := private.my_round(p_id, v_couple);
begin
  if v_round.sender <> v_me then
    raise exception 'FLOVE:FORBIDDEN';
  end if;
  if p_verdict is null or p_verdict not in ('yes', 'close', 'no') then
    raise exception 'FLOVE:INVALID:verdict';
  end if;
  if v_round.status <> 'guessed' then
    raise exception 'FLOVE:CONFLICT';
  end if;
  update public.guess_rounds r set verdict = p_verdict, judged_at = now(), status = 'done' where r.id = p_id;
  perform private.emit(v_couple, v_me, 'round_judged', 'guess', p_id, jsonb_build_object('kind', v_round.kind, 'verdict', p_verdict));
end
$$;

-- Into Our songs, under the hummer's name and with their words. Not before the guess: the title would be in the list.
create function public.save_round(p_id uuid) returns uuid
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_round public.guess_rounds := private.my_round(p_id, v_couple);
  v_song uuid;
begin
  if v_round.status not in ('guessed', 'done') then
    raise exception 'FLOVE:CONFLICT';
  end if;
  select s.id into v_song from public.songs s where s.round_id = p_id;
  if v_song is not null then
    return v_song;
  end if;
  insert into public.songs (couple_id, shared_by, service, external_id, own_title, own_artist, round_id)
  select v_couple, v_round.sender, 'hum', p_id::text, x.title, x.artist, p_id from public.guess_secrets x where x.round_id = p_id
  returning id into v_song;
  perform private.emit(v_couple, v_me, 'songs_changed', 'song', v_song, '{}'::jsonb, true);
  return v_song;
end
$$;

-- The hummer decides about their voice. From here on nobody can open the file; the app deletes it, and the night does if the app can't.
create function public.delete_round(p_id uuid) returns text
language plpgsql security definer set search_path = ''
as $$
declare
  v_me uuid := private.require_user();
  v_couple uuid := private.require_couple();
  v_path text;
begin
  delete from public.guess_rounds r where r.id = p_id and r.couple_id = v_couple and r.sender = v_me returning r.path into v_path;
  if not found then
    if exists (select 1 from public.guess_rounds r where r.id = p_id and r.couple_id = v_couple and r.status <> 'draft') then
      raise exception 'FLOVE:FORBIDDEN';
    end if;
    raise exception 'FLOVE:NOT_FOUND';
  end if;
  -- a push that still waits would lead nowhere
  update public.notification_outbox n set status = 'skipped'
  where n.status = 'pending' and n.collapse_key = 'guess:' || p_id::text;
  perform private.emit(v_couple, v_me, 'songs_changed', 'guess', p_id, '{}'::jsonb, true);
  return v_path;
end
$$;

-- Feed and push -----------------------------------------------------------------------------------------------------------------------

alter table private.push_types drop constraint push_types_open_target_check;
alter table private.push_types add constraint push_types_open_target_check check (open_target in (
  'home', 'questions', 'question', 'premium', 'tonight', 'feeling', 'us', 'memory', 'letters', 'letter', 'event', 'round', 'checkin',
  'dates', 'location', 'map', 'song', 'songs', 'guess'));
insert into private.push_types (type, title_key, body_key, open_target, with_subject) values
  ('round_sent', 'notif_round_sent_hum_title', 'notif_round_sent_hum_body', 'guess', true),
  ('round_guessed', 'notif_round_guessed_hum_title', 'notif_round_guessed_hum_body', 'guess', true),
  ('round_judged', 'notif_round_judged_title', 'notif_round_judged_yes_body', 'guess', true);

-- As before (20261231280000), with the texts of the guessing rounds.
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
    -- M21D: "does it count?" replaces "hummed something" of the same round
    when new.type in ('round_sent', 'round_guessed', 'round_judged') then 'guess:' || new.subject_id::text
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

  -- M21D: the texts of a guessing round name its kind ("hummed something for you"), and a guess or an answer how it went
  if new.type in ('round_sent', 'round_guessed', 'round_judged') then
    v_body_key := 'notif_' || new.type || '_' || coalesce(new.payload ->> 'verdict', new.payload ->> 'kind') || '_body';
  end if;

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
    if new.type in ('round_sent', 'round_guessed') then
      v_title_key := 'notif_' || new.type || '_' || (new.payload ->> 'kind') || '_title';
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

-- Clean-up, account, export (4.12) ------------------------------------------------------------------------------------------------------

-- Every night, before the files are listed: recordings of rounds done 30 days ago that nobody kept, and drafts that were never sent.
create function private.hum_cleanup() returns void
language sql security definer set search_path = ''
as $$
  update public.guess_rounds r set audio_deleted_at = now()
  where r.status = 'done' and r.audio_deleted_at is null and coalesce(r.judged_at, r.guessed_at) < now() - interval '30 days'
    and not exists (select 1 from public.songs s where s.round_id = r.id);
  delete from public.guess_rounds r where r.status = 'draft' and r.created_at < now() - interval '7 days';
$$;
select cron.schedule('hum-cleanup', '15 3 * * *', $$select private.hum_cleanup()$$);

create or replace function public.account_files(p_user uuid) returns table (bucket text, path text)
language sql stable security definer set search_path = ''
as $$
  select o.bucket_id, o.name
  from storage.objects o
  where (o.bucket_id in ('avatars', 'exports') and (storage.foldername(o.name))[1] = p_user::text)
     or (o.bucket_id in ('couple-media', 'couple-audio') and coalesce(o.owner_id, o.owner::text) = p_user::text)
  order by 1, 2
$$;

create or replace function public.purge_orphans(p_limit int default 1000) returns table (bucket text, path text)
language plpgsql security definer set search_path = ''
as $$
#variable_conflict use_column
begin
  delete from public.couples c
  where c.status = 'ended' and not exists (select 1 from public.couple_members m where m.couple_id = c.id);
  return query
    select o.bucket_id, o.name
    from storage.objects o
    where (o.bucket_id = 'couple-media' and not exists (
             select 1 from public.couples c where c.id::text = (storage.foldername(o.name))[1]))
       or (o.bucket_id in ('avatars', 'exports') and not exists (
             select 1 from public.profiles p where p.id::text = (storage.foldername(o.name))[1]))
       or (o.bucket_id = 'exports' and o.created_at < now() - interval '7 days')
       -- a recording without a round, or of one whose time is over
       or (o.bucket_id = 'couple-audio' and not exists (
             select 1 from public.guess_rounds r where r.path = o.name and r.audio_deleted_at is null))
    order by o.created_at
    limit p_limit;
end
$$;

create or replace function private.song_link(p_service text, p_external_id text) returns text
language sql immutable set search_path = ''
as $$
  select case p_service when 'spotify' then 'https://open.spotify.com/track/' when 'youtube' then 'https://music.youtube.com/watch?v=' end
    || p_external_id
$$;

-- My hums with my voice, and my guesses. Never the partner's voice.
alter function private.export_own_extras(uuid) rename to export_own_extras_m21c;
create function private.export_own_extras(p_couple uuid) returns jsonb
language sql stable security definer set search_path = ''
as $$
  select private.export_own_extras_m21c(p_couple) || jsonb_build_object(
    'my_hums', coalesce((
      select jsonb_agg(jsonb_build_object('title', x.title, 'artist', x.artist, 'hint', x.hint, 'at', r.sent_at,
        'how_it_went', r.verdict, 'recording', case when r.audio_deleted_at is null
          then jsonb_build_object('bucket', 'couple-audio', 'path', r.path) end) order by r.sent_at)
      from public.guess_rounds r join public.guess_secrets x on x.round_id = r.id
      where r.couple_id = p_couple and r.sender = auth.uid() and r.kind = 'hum' and r.status <> 'draft'), '[]'::jsonb),
    'my_song_guesses', coalesce((
      select jsonb_agg(jsonb_build_object('kind', r.kind, 'guess', r.guess, 'title', x.title, 'artist', x.artist,
        'how_it_went', r.verdict, 'at', r.guessed_at) order by r.guessed_at)
      from public.guess_rounds r join public.guess_secrets x on x.round_id = r.id
      where r.couple_id = p_couple and r.guesser = auth.uid() and r.status in ('guessed', 'done')), '[]'::jsonb))
$$;

-- Test partner -----------------------------------------------------------------------------------------------------------------------------

-- The app makes a tune and uploads it between `hum_draft` and `hum_send`; everything else is one tap.
alter function private.dev_run_action(uuid, uuid, text, jsonb) rename to dev_run_action_m21c;
create function private.dev_run_action(p_caller uuid, p_bot uuid, p_action text, p_args jsonb) returns jsonb
language plpgsql set search_path = ''
as $$
declare
  v_couple uuid := private.my_couple_id();
  v_id uuid;
begin
  case p_action
    when 'hum_draft' then
      v_id := gen_random_uuid();
      return jsonb_build_object('action', p_action, 'result', 'ok', 'round_id', v_id, 'path', public.create_round(v_id,
        'Ode to Joy', 'Ludwig van Beethoven', 'It is about joy.', (p_args ->> 'duration_ms')::int,
        (select array_agg(e::smallint) from jsonb_array_elements_text(p_args -> 'peaks') e)));
    when 'hum_send' then
      perform public.send_round((p_args ->> 'round_id')::uuid);
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'guess_hum', 'guess_hum_right' then
      select r.id into v_id from public.guess_rounds r
      where r.couple_id = v_couple and r.guesser = p_bot and r.status = 'sent' order by r.sent_at limit 1;
      if v_id is null then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      perform public.guess_round(v_id, case when p_action = 'guess_hum' then 'Something with la la la'
        -- the bot can't know it either, so it looks where it may not
        else (select x.title from public.guess_secrets x where x.round_id = v_id) end);
      return jsonb_build_object('action', p_action, 'result', 'ok');

    when 'judge_guess' then
      select r.id into v_id from public.guess_rounds r
      where r.couple_id = v_couple and r.sender = p_bot and r.status = 'guessed' order by r.guessed_at limit 1;
      if v_id is null then
        return jsonb_build_object('action', p_action, 'result', 'nothing_pending');
      end if;
      perform public.judge_round(v_id, 'close');
      return jsonb_build_object('action', p_action, 'result', 'ok');

    else
      return private.dev_run_action_m21c(p_caller, p_bot, p_action, p_args);
  end case;
end
$$;

alter function private.dev_pending_actions(uuid, uuid) rename to dev_pending_actions_m21c;
create function private.dev_pending_actions(p_caller uuid, p_bot uuid) returns text[]
language sql set search_path = ''
as $$
  select private.dev_pending_actions_m21c(p_caller, p_bot)
    || case when exists (select 1 from public.guess_rounds r where r.guesser = p_bot and r.status = 'sent') then array['guess_hum'] else '{}' end
    || case when exists (select 1 from public.guess_rounds r where r.sender = p_bot and r.status = 'guessed') then array['judge_guess'] else '{}' end
$$;

-- Who may call what --------------------------------------------------------------------------------------------------------------------------

revoke execute on function
  public.round_list(), public.create_round(uuid, text, text, text, int, smallint[], text), public.send_round(uuid),
  public.open_hint(uuid), public.guess_round(uuid, text), public.judge_round(uuid, text), public.save_round(uuid),
  public.delete_round(uuid) from public, anon;
grant execute on function
  public.round_list(), public.create_round(uuid, text, text, text, int, smallint[], text), public.send_round(uuid),
  public.open_hint(uuid), public.guess_round(uuid, text), public.judge_round(uuid, text), public.save_round(uuid),
  public.delete_round(uuid) to authenticated;
revoke execute on function
  private.hum_path(uuid, uuid), private.hums_for(uuid, uuid), private.hum_week_limit(), private.hum_week(uuid, uuid),
  private.title_key(text), private.round_json(public.guess_rounds, uuid), private.my_round(uuid, uuid), private.hum_cleanup(),
  private.export_own_extras_m21c(uuid), private.dev_run_action(uuid, uuid, text, jsonb), private.dev_pending_actions(uuid, uuid)
  from public, anon, authenticated;
-- the export runs as the reader and needs it
revoke execute on function private.export_own_extras(uuid) from public, anon;
grant execute on function private.export_own_extras(uuid) to authenticated;
